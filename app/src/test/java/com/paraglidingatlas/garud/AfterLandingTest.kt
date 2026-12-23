package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.GearDue
import com.paraglidingatlas.garud.data.GearLog
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Retrieve
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.VoiceNote
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.record.VoiceNoteRules
import com.paraglidingatlas.garud.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

/** Voice notes (B5), retrieve text (S1) and the gear log (P2). */
class AfterLandingTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L

    // ---------- voice notes ----------

    @Test
    fun voiceNotesRoundTripInNotesJsonAndKeepTheRating() {
        val dir = tmp.newFolder("flight")
        var notes = FlightNotes(rating = SelfRating(2, 4, 3, "windy"))
        notes = VoiceNoteRules.add(notes, VoiceNote("voice-2000.m4a", 2000, 12_400))
        notes = VoiceNoteRules.add(notes, VoiceNote("voice-1000.m4a", 1000, 20_000))
        FlightFiles.writeNotes(dir, notes)
        val back = FlightFiles.readNotes(dir)
        assertEquals(notes, back)
        assertEquals(listOf(1000L, 2000L), back.voiceNotes.map { it.t }) // sorted by moment
        assertEquals(SelfRating(2, 4, 3, "windy"), back.rating)

        val removed = VoiceNoteRules.remove(back, "voice-1000.m4a")
        FlightFiles.writeNotes(dir, removed)
        assertEquals(listOf("voice-2000.m4a"), FlightFiles.readNotes(dir).voiceNotes.map { it.file })
        assertEquals(back.rating, FlightFiles.readNotes(dir).rating)
    }

    @Test
    fun voiceNoteNamesAndPins() {
        assertEquals("voice-5000.m4a", VoiceNoteRules.fileName(5000, emptyList()))
        assertEquals("voice-5000-2.m4a", VoiceNoteRules.fileName(5000, listOf("voice-5000.m4a", "voice-5000-1.m4a")))
        assertEquals(20_000L, VoiceNoteRules.clampLength(25_000))
        val f = VoiceNoteRules.fractions(listOf(VoiceNote("a", 1000, 1), VoiceNote("b", 61_000, 1), VoiceNote("c", 999_000, 1)), 1000, 120)
        assertEquals(listOf(0f, 0.5f, 1f), f)
    }

    // ---------- retrieve ----------

    private val field = Place("Kerio landing", 0.6700, 35.5200, 1250.0)
    private val far = Place("Iten", 0.6700, 35.6000, 2300.0)

    @Test
    fun nearestSavedPlaceWithinOneKilometre() {
        // About 450 m from the landing field, 9 km from Iten.
        assertEquals("Kerio landing", Retrieve.nearest(0.6740, 35.5200, listOf(far, field))?.place?.name)
        // 2 km away: nothing is near.
        assertNull(Retrieve.nearest(0.6880, 35.5200, listOf(far, field)))
        assertNull(Retrieve.nearest(0.0, 0.0, emptyList()))
    }

    @Test
    fun retrieveMessageText() {
        val landed = 1_766_500_320_000L // 14:32 UTC
        val near = Retrieve.nearest(0.6740, 35.5200, listOf(field))
        val m = Retrieve.message(landed, 0.674, 35.52, "1 420 m", near, test = false, zone = utc)
        assertEquals(
            "Landed safely at 14:32.\nNear Kerio landing.\nPosition: 0.67400, 35.52000.\n" +
                "Map: https://maps.google.com/?q=0.67400,35.52000\nAltitude 1 420 m.\nSent from Garud.", m
        )
        val t = Retrieve.message(landed, -0.5, 35.0, null, null, test = true, zone = utc)
        assertTrue(t.startsWith("TEST ONLY. Landed safely at 14:32."))
        assertFalse(t.contains("Near"))
        assertFalse(t.contains("Altitude"))
    }

    @Test
    fun retrieveNumberCleaning() {
        assertEquals("+254700123456", Retrieve.cleanNumber(" +254 700 123 456 "))
        assertEquals("+254700123456", Retrieve.cleanNumber("00254 700-123-456"))
        assertNull(Retrieve.cleanNumber("12"))
    }

    @Test
    fun retrieveAndGearScreensSurviveTheBackStack() {
        assertEquals(Screen.Retrieve("20261223-101500"), Screen.parse(Screen.Retrieve("20261223-101500").key))
        assertEquals(Screen.Gear, Screen.parse("gear"))
        assertNull(Screen.parse("retrieve/"))
    }

    // ---------- gear ----------

    private fun flight(id: String, startMs: Long, hours: Double) =
        FlightSummary(id, startMs, (hours * 3600).toLong(), 2000, 2f, 10f, null, null, null)

    private val now = 1_800_000_000_000L
    private val flights = listOf(
        flight("20261101-100000", now - 50 * day, 2.0),
        flight("20261201-100000", now - 20 * day, 1.5),
        flight("demo-20261210-100000", now - 10 * day, 3.0) // sample: never counted
    )

    @Test
    fun hoursCountRealFlightsOnly() {
        assertEquals(3.5, Gear.loggedHours(flights, null), 1e-9)
        assertEquals(1.5, Gear.loggedHours(flights, now - 30 * day), 1e-9)
        val wing = Wing(make = "Advance", model = "Iota 2", generic = false, hoursOffset = 40.0)
        assertEquals(43.5, Gear.wingHours(wing, GearLog(), flights), 1e-9)
        assertEquals(41.5, Gear.wingHours(wing, GearLog(wingSinceMs = now - 30 * day), flights), 1e-9)
    }

    @Test
    fun newWingStartsItsHoursButGenericToNamedKeepsThem() {
        val iota = Wing(make = "Advance", model = "Iota 2", generic = false)
        val first = Gear.forWing(GearLog(), iota, now)
        assertEquals("Advance Iota 2", first.wingName)
        assertNull(first.wingSinceMs) // generic placeholder to his wing: every flight counts
        val checked = first.copy(wingCheckMs = now - day)
        assertEquals(checked, Gear.forWing(checked, iota, now + day)) // same wing, no change
        val other = Gear.forWing(checked, Wing(make = "Ozone", model = "Rush 6", generic = false), now)
        assertEquals(now, other.wingSinceMs)
        assertNull(other.wingCheckMs)
    }

    @Test
    fun dueDatesAndOverdue() {
        val log = GearLog(reservePackedMs = now - 157 * day, harnessCheckMs = now - 400 * day, repackDays = 180)
        val reserve = Gear.reserveRepack(log, now)
        assertEquals(23, reserve.daysLeft)
        assertEquals("Due in 23 days", reserve.text)
        val harness = Gear.harnessCheck(log, now)
        assertTrue(harness.overdue)
        assertEquals("Overdue", harness.text)
        assertEquals("Set the date", Gear.reserveRepack(GearLog(), now).text)
        // Home shows the overdue harness before the reserve.
        assertEquals("Harness", Gear.next(listOf(reserve, harness))?.item)
        assertNull(Gear.next(listOf(Gear.reserveRepack(GearLog(), now))))
    }

    @Test
    fun lineCheckByHoursOrTwoYears() {
        val wing = Wing(make = "Advance", model = "Iota 2", generic = false, hoursOffset = 97.0)
        // No check recorded: hours from new, no date.
        val fromNew = Gear.lineCheck(wing, GearLog(), flights, now)
        assertTrue(fromNew.overdue) // 97 + 3.5 h is past 100 h
        assertNull(fromNew.daysLeft)
        // Checked 30 days ago: 1.5 h flown since, 700 days left.
        val checked = Gear.lineCheck(wing, GearLog(wingCheckMs = now - 30 * day), flights, now)
        assertEquals(700, checked.daysLeft)
        assertEquals(98.5, checked.hoursLeft!!, 1e-9)
        assertEquals("Due in 700 days or 99 h", checked.text)
        // Over two years since the check: overdue by date even with few hours.
        assertTrue(Gear.lineCheck(wing, GearLog(wingCheckMs = now - 731 * day), flights, now).overdue)
        assertEquals("Due in 5 h of flying", GearDue("Wing", "Line check", null, 4.2).text)
        // No wing entered yet: no line check to count.
        assertEquals("Set the date", Gear.lineCheck(Wing(), GearLog(), flights, now).text)
    }

    @Test
    fun datesAsTyped() {
        val d = Gear.parseDate("2026-11-03", utc)!!
        assertEquals(d, Gear.parseDate("3.11.2026", utc))
        assertEquals(d, Gear.parseDate("03/11/2026", utc))
        assertEquals("2026-11-03", Gear.formatDate(d, utc))
        assertNull(Gear.parseDate("2026-02-30", utc))
        assertNull(Gear.parseDate("yesterday", utc))
        assertNull(Gear.parseDate("3.11.26", utc))
    }

    @Test
    fun gearFileRoundTripAndDamage() {
        val f = File(tmp.root, "gear.json")
        assertEquals(GearLog(), Gear.read(f))
        val g = GearLog("Advance Iota 2", now - day, now - 2 * day, "Supair", "Delight 3", now - 3 * day, "Companion", "SQR 100", now - 4 * day, 120)
        Gear.write(f, g)
        assertEquals(g, Gear.read(f))
        f.writeText("{not json")
        assertEquals(GearLog(), Gear.read(f))
    }
}
