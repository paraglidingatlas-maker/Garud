package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Account
import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.Cloud
import com.paraglidingatlas.garud.data.CloudFlight
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.LocalFlight
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.Session
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

// Wave 8, 8.4: accounts and the logbook in the cloud (docs/specs/8.4.md).
class AccountTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun cloud(id: String, stamp: String = "aa", removed: Boolean = false, start: Long = 0) =
        CloudFlight(id, start, 60, 1.0, 100, stamp, removed)

    private fun flight(root: File, startMs: Long = 1_766_400_000_000): File {
        val (samples, rr) = DemoFlights.build(seed = 3, startMs = startMs, plannedS = 600)
        val id = FlightImport.idFor(samples.first().t)
        val dir = File(root, id)
        FlightFiles.write(dir, id, samples, rr)
        return dir
    }

    @Test
    fun aNewFlightGoesUpAndAnUnchangedOneDoesNot() {
        val local = listOf(LocalFlight("a", "s1"), LocalFlight("b", "s2"), LocalFlight("c", "s3"))
        val plan = Cloud.plan(local, listOf(cloud("a", "s1"), cloud("b", "old")), uploaded = mapOf("b" to "s2"), emptySet(), emptySet())
        // a: the cloud has this very stamp. b: the cloud's stamp is another phone's, but this phone copied s2. c: new.
        assertEquals(listOf("c"), plan.upload)
        assertTrue(plan.download.isEmpty() && plan.remove.isEmpty())
    }

    @Test
    fun aChangedFlightGoesUpAgain() {
        val plan = Cloud.plan(listOf(LocalFlight("a", "s2")), listOf(cloud("a", "s1")), mapOf("a" to "s1"), emptySet(), emptySet())
        assertEquals(listOf("a"), plan.upload)
    }

    @Test
    fun aFlightTheCloudListsButDoesNotKnowFromThisPhoneGoesUpOnce() {
        // Signed out and in again: nothing remembered, but the cloud's stamp matches, so nothing is copied.
        assertTrue(Cloud.plan(listOf(LocalFlight("a", "s1")), listOf(cloud("a", "s1")), emptyMap(), emptySet(), emptySet()).upload.isEmpty())
        // Remembered as copied, but the cloud never listed it (the listing failed): copied again.
        assertEquals(listOf("a"), Cloud.plan(listOf(LocalFlight("a", "s1")), emptyList(), mapOf("a" to "s1"), emptySet(), emptySet()).upload)
    }

    @Test
    fun aFlightRemovedOnPurposeNeitherComesBackNorGoesUp() {
        val plan = Cloud.plan(listOf(LocalFlight("kept-here", "s")), listOf(cloud("kept-here", removed = true), cloud("gone", removed = true)),
            emptyMap(), emptySet(), emptySet())
        assertTrue("another phone keeps its copy and does not copy it up", plan.upload.isEmpty())
        assertTrue("a removed flight is never brought down", plan.download.isEmpty())
    }

    @Test
    fun cloudFlightsNotHereComeDownNewestFirstUnlessSeenOrQueuedForRemoval() {
        val there = listOf(cloud("old", start = 1), cloud("new", start = 9), cloud("seen", start = 5), cloud("deleting", start = 7), cloud("here", start = 3))
        val plan = Cloud.plan(listOf(LocalFlight("here", "aa")), there, emptyMap(), pendingRemoval = setOf("deleting"), seen = setOf("seen"))
        assertEquals(listOf("new", "old"), plan.download)
        assertEquals(listOf("deleting"), plan.remove)
        assertTrue(plan.upload.isEmpty())
    }

    @Test
    fun aQueuedRemovalIsDroppedWhenTheFlightIsOnThePhoneAgain() {
        val plan = Cloud.plan(listOf(LocalFlight("back", "s")), listOf(cloud("back", "s")), emptyMap(), setOf("back", "gone"), emptySet())
        assertEquals(listOf("gone"), plan.remove)
        assertEquals(listOf("back"), plan.keep)
    }

    @Test
    fun theStampChangesWithTheNotesAndIgnoresLeftovers() {
        val dir = flight(tmp.newFolder("flights"))
        val s1 = Cloud.stamp(dir)
        assertTrue(s1.matches(Regex("^[0-9a-f]{16}$")))
        assertEquals(s1, Cloud.stamp(dir))
        File(dir, "notes.json.tmp").writeText("half")
        assertEquals("a leftover file is not part of the flight", s1, Cloud.stamp(dir))
        FlightFiles.writeNotes(dir, FlightNotes(SelfRating(2, 4, 3, "Smooth")))
        assertNotEquals(s1, Cloud.stamp(dir))
    }

    @Test
    fun aFlightZipRestoresOnAnotherPhoneAndIsNotAddedTwice() {
        val dir = flight(tmp.newFolder("flights"))
        FlightFiles.writeNotes(dir, FlightNotes(SelfRating(2, 4, 3, "Smooth")))
        File(dir, "voice-1766400300000.m4a").writeBytes(ByteArray(3000) { (it * 7).toByte() })
        File(dir, FlightFiles.ACCEL).writeText("t,g\n")
        File(dir, "notes.json.tmp").writeText("half")
        val zip = ByteArrayOutputStream().also { Cloud.zipFlight(dir, it) }.toByteArray()

        val other = tmp.newFolder("other")
        val r = Backup.restore(ByteArrayInputStream(zip), other, tmp.newFolder("t1"))
        assertNull(r.error)
        assertEquals(listOf(dir.name), r.addedIds)
        val got = File(other, dir.name)
        assertEquals(Cloud.files(dir).map { it.name }, Cloud.files(got).map { it.name })
        assertFalse(File(got, "notes.json.tmp").exists())
        assertEquals("Smooth", FlightFiles.readNotes(got).rating?.text)
        assertEquals(File(dir, FlightFiles.SAMPLES).readText(), File(got, FlightFiles.SAMPLES).readText())

        val again = Backup.restore(ByteArrayInputStream(zip), other, tmp.newFolder("t2"))
        assertEquals(0, again.added)
        assertEquals(1, again.alreadyHere)

        // A cloud zip is read for its own flight only, and within a size limit.
        val two = tmp.newFolder("two")
        val d2 = flight(two, startMs = 1_766_500_000_000)
        val both = ByteArrayOutputStream().also { Backup.export(two.also { dir.copyRecursively(File(it, dir.name)) }, it, null, false) }.toByteArray()
        val fresh = tmp.newFolder("fresh")
        val only = Backup.restore(ByteArrayInputStream(both), fresh, tmp.newFolder("t4"), onlyId = d2.name)
        assertEquals(listOf(d2.name), only.addedIds)
        assertFalse(File(fresh, dir.name).exists())
        assertTrue(Backup.restore(ByteArrayInputStream(zip), tmp.newFolder("small"), tmp.newFolder("t5"), maxTotal = 1000).error != null)

        // Lean: no voice notes and no accelerometer peaks, everything else the same.
        val lean = ByteArrayOutputStream().also { Cloud.zipFlight(dir, it, lean = true) }.toByteArray()
        val third = tmp.newFolder("third")
        assertEquals(1, Backup.restore(ByteArrayInputStream(lean), third, tmp.newFolder("t3")).added)
        val names = Cloud.files(File(third, dir.name)).map { it.name }
        assertFalse(names.any { it.endsWith(".m4a") } || FlightFiles.ACCEL in names)
        assertTrue(FlightFiles.SAMPLES in names && FlightFiles.NOTES in names)
    }

    @Test
    fun theSettingsStampIgnoresOrderAndSeesAChange() {
        val a = JSONObject().put("app", "garud").put("prefs", JSONObject().put("x", 1).put("y", "z"))
        val b = JSONObject().put("prefs", JSONObject().put("y", "z").put("x", 1)).put("app", "garud")
        assertEquals(Cloud.settingsStamp(a, mapOf("gear.json" to "{}", "places.json" to "[]")),
            Cloud.settingsStamp(b, mapOf("places.json" to "[]", "gear.json" to "{}")))
        assertNotEquals(Cloud.settingsStamp(a, emptyMap()), Cloud.settingsStamp(a, mapOf("gear.json" to "{}")))
        assertNotEquals(Cloud.settingsStamp(a, emptyMap()),
            Cloud.settingsStamp(JSONObject().put("app", "garud").put("prefs", JSONObject().put("x", 2).put("y", "z")), emptyMap()))
    }

    @Test
    fun emailsAndCodesAreChecked() {
        assertEquals("pilot@example.com", Account.cleanEmail("  Pilot@Example.com "))
        for (bad in listOf("", "pilot", "pilot@", "@example.com", "pilot@example", "a b@example.com", "pilot@@example.com", "p@e.c"))
            assertNull(bad, Account.cleanEmail(bad))
        assertEquals("123456", Account.cleanCode("123 456"))
        assertEquals("12345678", Account.cleanCode("1234-5678"))
        for (bad in listOf("", "12345", "12345678901", "12a456", "abcdef")) assertNull(bad, Account.cleanCode(bad))
    }

    @Test
    fun refusalsAreReadFromAllThreeServices() {
        // Auth.
        assertEquals(Account.BAD_CODE, Account.errorCode(403, """{"code":403,"error_code":"otp_expired","msg":"Token has expired or is invalid"}"""))
        assertEquals(Account.EMAIL_LIMIT, Account.errorCode(429, """{"code":429,"error_code":"over_email_send_rate_limit","msg":"email rate limit exceeded"}"""))
        // The database: our own codes, and a token that ran out.
        assertEquals(Account.FILES_LEFT, Account.errorCode(400, """{"code":"P0001","details":null,"hint":null,"message":"files_left"}"""))
        assertEquals(Account.AUTH, Account.errorCode(401, """{"code":"PGRST303","message":"JWT expired"}"""))
        assertEquals("http_403", Account.errorCode(403, """{"code":"42501","message":"permission denied for function get_flight"}"""))
        // Storage answers 400 whatever went wrong; the real status is inside.
        assertEquals(Account.NO_FILE, Account.errorCode(400, """{"statusCode":"404","error":"not_found","message":"Object not found","code":"NoSuchKey"}"""))
        assertEquals(Account.REFUSED, Account.errorCode(400, """{"statusCode":"403","error":"Unauthorized","message":"new row violates row-level security policy","code":"AccessDenied"}"""))
        assertEquals(Account.AUTH, Account.errorCode(400, """{"statusCode":"403","error":"Unauthorized","message":"jwt expired"}"""))
        // Not JSON at all.
        assertEquals("http_502", Account.errorCode(502, "<html>Bad gateway</html>"))
        assertEquals(Account.AUTH, Account.errorCode(401, ""))
        // Every refusal has words, and none shows a raw status where a known code exists.
        assertTrue(Account.words(LiveResult.Failed(Account.BAD_CODE)).contains("code"))
        assertTrue(Account.words(LiveResult.Failed(LiveResult.OFFLINE, offline = true)).contains("No signal"))
        assertTrue(Account.words(LiveResult.Failed(Account.EMAIL_LIMIT, offline = true)).contains("few minutes"))
    }

    @Test
    fun aSessionIsReadFromAuthAndKeptAcrossARefresh() {
        val uid = "a074bf36-ccad-465d-b0f7-a165fe864b0d"
        val first = Account.sessionFromAuth(
            """{"access_token":"AAA","token_type":"bearer","expires_in":3600,"refresh_token":"r1","user":{"id":"$uid","email":"p@example.com"}}""", 1000)!!
        assertEquals(Session(uid, "p@example.com", "AAA", "r1", 1000 + 3_600_000), first)
        // A refresh may leave the user out: the id and email stay, the tokens change.
        val second = Account.sessionFromAuth("""{"access_token":"BBB","expires_in":60,"refresh_token":"r2"}""", 5000, first)!!
        assertEquals(Session(uid, "p@example.com", "BBB", "r2", 65_000), second)
        assertNull(Account.sessionFromAuth("""{"access_token":"BBB","refresh_token":"r2"}""", 0))
        assertNull(Account.sessionFromAuth("""{"msg":"no"}""", 0, first))
        assertEquals(second, Account.sessionFrom(Account.sessionJson(second)))
        assertNull(Account.sessionFrom("""{"uid":"not-a-user","access":"a","refresh":"r"}"""))
        assertNull(Account.sessionFrom(null))
    }

    @Test
    fun theCloudListIsReadAndOddIdsAreLeftOut() {
        val l = Account.listFrom("""{"bytes": 409000, "max_bytes": 314572800, "flights": [
            {"at": 1, "id": "20261231-101500", "dur": 5400, "dist": 23.4, "bytes": 400000, "stamp": "abcdef0123", "start": 1798712100000, "removed": false},
            {"id": "gone", "removed": true}, {"id": "../etc", "removed": false}]}""")
        assertEquals(409000L, l.bytes)
        assertEquals(listOf("20261231-101500", "gone"), l.flights.map { it.id })
        assertEquals(listOf("20261231-101500"), l.kept.map { it.id })
        assertEquals(CloudFlight("20261231-101500", 1798712100000, 5400, 23.4, 400000, "abcdef0123"), l.flights[0])
        val pages = Account.pagesFrom("""[{"id":"samplerj296i","site":"Kerio","date":"31 Dec 2026","shared_at":5,"until":9},{"id":"BAD"}]""")
        assertEquals(1, pages.size)
        assertTrue(pages[0].url.endsWith("#samplerj296i"))
    }

    @Test
    fun pathsStayInTheUsersFolderAndTheOutcomeReadsPlainly() {
        val uid = "a074bf36-ccad-465d-b0f7-a165fe864b0d"
        // The same forms the storage rule allows (schema.sql).
        val rule = Regex("^[0-9a-f-]{36}/(settings\\.zip|f/[A-Za-z0-9][A-Za-z0-9_-]{0,63}\\.zip)$")
        assertTrue(rule.matches(Account.flightPath(uid, "20261231-101500")))
        assertTrue(rule.matches(Account.settingsPath(uid)))
        assertTrue(Account.flightPath(uid, "x").startsWith(Account.flightsFolder(uid) + "/"))
        assertEquals("Everything is in the cloud.", Cloud.outcome(0, 0, 0, 0, false))
        assertEquals("3 flights copied up, 1 flight brought down.", Cloud.outcome(3, 1, 0, 0, false))
        assertEquals("1 flight removed from the cloud.", Cloud.outcome(0, 0, 1, 0, false))
        assertEquals("Your room in the cloud is full: 2 flights left on the phone only.", Cloud.outcome(0, 0, 0, 2, true))
        assertEquals("The cloud service is full for now: 2 flights left on the phone only.", Cloud.outcome(0, 0, 0, 2, true, serviceFull = true))
        assertEquals("1 flight copied up. 1 flight left on the phone only (too big, or refused).", Cloud.outcome(1, 0, 0, 1, false))
        assertEquals("340 KB", Account.sizeText(340 * 1024))
        assertEquals("12.3 MB", Account.sizeText((12.3 * 1024 * 1024).toLong()))
    }

    @Test
    fun theAccountNeverActsInTheAirAndItsTokensStayOutOfBackups() {
        val sync = File("src/main/java/com/paraglidingatlas/garud/data/CloudSync.kt").readText()
        // Every step of a run, and the settings fetch, checks the guard.
        assertTrue(Regex("inAir\\(\\)").findAll(sync).count() >= 7)
        for (rules in listOf("backup_rules.xml", "data_extraction_rules.xml")) {
            val text = File("src/main/res/xml/$rules").readText()
            assertFalse("$rules must not carry the account file", text.contains("garud.account"))
            assertFalse("$rules must stay a list of includes", text.contains("<exclude"))
        }
        val store = File("src/main/java/com/paraglidingatlas/garud/data/Account.kt").readText()
        assertTrue(store.contains("private const val FILE = \"garud.account\""))
    }
}
