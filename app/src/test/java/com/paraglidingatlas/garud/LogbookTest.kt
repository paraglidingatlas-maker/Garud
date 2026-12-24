package com.paraglidingatlas.garud

// Wave 5, R7: logbook search, filters, totals, site lookup, notes fields and the IGC header.

import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.IgcCheck
import com.paraglidingatlas.garud.data.Logbook
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookFilter
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SitePoint
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.rowNumbers
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.AltUnit
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.TimeZone

class LogbookTest {
    private val utc = TimeZone.getTimeZone("UTC")
    // 24 Dec 2026 10:00 UTC and 3 Jun 2025 12:00 UTC
    private val dec2026 = 1798106400000L
    private val jun2025 = 1748952000000L

    private fun e(
        id: String, start: Long = dec2026, site: String = "", wing: String = "", text: String = "", hr: Int? = null,
        sample: Boolean = false, airtime: Long = 3600, km: Float = 10f
    ) = LogbookEntry(id, start, airtime, km, 2000, hr, site, wing, text, sample, false)

    private val list = listOf(
        e("a", site = "Kerio View", wing = "Advance Iota 2", text = "Strong thermals on the ridge", hr = 120),
        e("b", start = jun2025, site = "Bir Billing", wing = "Ozone Rush 6", text = "Long glide", airtime = 7200, km = 40f),
        e("c", site = "Ölüdeniz", wing = "Advance Iota 2", sample = true, airtime = 1800, km = 5f)
    )

    @Test fun searchMatchesSiteWingNotesAndDate() {
        fun ids(q: String) = Logbook.filter(list, LogbookFilter(query = q), utc).map { it.id }
        assertEquals(listOf("a"), ids("kerio"))
        assertEquals(listOf("a", "c"), ids("iota"))
        assertEquals(listOf("b"), ids("glide"))
        assertEquals(listOf("b"), ids("jun 2025"))
        assertEquals(listOf("b"), ids("2025-06-03"))
        assertEquals(listOf("a", "c"), ids("24 december"))
        // Accents and case do not matter; every word must match.
        assertEquals(listOf("c"), ids("OLUDENIZ"))
        assertEquals(listOf("a"), ids("iota ridge"))
        assertEquals(emptyList<String>(), ids("iota glide"))
        assertEquals(3, ids("   ").size)
    }

    @Test fun filtersCombine() {
        fun ids(f: LogbookFilter) = Logbook.filter(list, f, utc).map { it.id }
        assertEquals(listOf("a", "c"), ids(LogbookFilter(year = 2026)))
        assertEquals(listOf("a"), ids(LogbookFilter(year = 2026, showSamples = false)))
        assertEquals(listOf("b"), ids(LogbookFilter(site = "bir billing")))
        assertEquals(listOf("a", "c"), ids(LogbookFilter(wing = "Advance Iota 2")))
        assertEquals(listOf("a"), ids(LogbookFilter(wing = "Advance Iota 2", withPulse = true)))
        assertEquals(emptyList<String>(), ids(LogbookFilter(year = 2025, wing = "Advance Iota 2")))
        assertEquals(listOf("c"), ids(LogbookFilter(query = "iota", withPulse = false, site = "Ölüdeniz")))
    }

    @Test fun totalsAndChoices() {
        val t = Logbook.totals(Logbook.filter(list, LogbookFilter(showSamples = false), utc))
        assertEquals(2, t.flights)
        assertEquals(10_800L, t.airtimeS)
        assertEquals(50.0, t.distanceKm, 1e-6)
        assertEquals(listOf(2026, 2025), Logbook.years(list, utc))
        assertEquals(listOf("Advance Iota 2", "Ozone Rush 6"), Logbook.wings(list))
        assertEquals(3, Logbook.sites(list).size)
        assertFalse(Logbook.sites(list + e("d")).contains(""))
    }

    @Test fun rowShowsThePilotsUnits() {
        val row = e("a", airtime = 6120, km = 23.4f)
        assertEquals("1:42 h  ·  23.4 km  ·  2 000 m max", rowNumbers(row, Units()))
        assertEquals("1:42 h  ·  14.5 mi  ·  6 562 ft max", rowNumbers(row, Units(altUnit = AltUnit.FT, distUnit = DistUnit.MI)))
    }

    private fun site(name: String, lat: Double, lon: Double) = Site(
        id = name.lowercase(), name = name, regionId = "r", areaLat = lat, areaLon = lon, summary = "", wind = emptyList(),
        windBad = emptyList(), windNote = "", season = "", rating = "", rules = "", contacts = "", hazards = emptyList(),
        takeoffs = listOf(SitePoint("Take-off", lat, lon, 2000.0)), landings = emptyList(), coordsNote = "",
        episodes = emptyList(), checked = false, source = "test", credit = ""
    )

    @Test fun siteLookupPrefersAtlasTakeOffsWithinTwoKilometres() {
        val sites = listOf(site("Kerio View", 0.6730, 35.5080), site("Far Away", 0.7500, 35.5080))
        val places = listOf(Place("Home hill", 0.6731, 35.5081, 2000.0), Place("Back field", 0.6900, 35.5080, 1800.0))
        // About 1.1 km from Kerio View's take-off, nearer still to "Home hill": the Atlas site wins.
        assertEquals("Kerio View", Logbook.siteName(0.6830, 35.5080, sites, places))
        // No site within 2 km, a place is: the place.
        assertEquals("Back field", Logbook.siteName(0.7050, 35.5080, sites, places))
        // Nothing near.
        assertEquals("", Logbook.siteName(1.5, 36.0, sites, places))
        assertEquals(listOf("Kerio View", "Home hill", "Back field", "Far Away"), Logbook.nearbyNames(0.6730, 35.5080, sites, places))
    }

    @Test fun notesKeepTheNewFieldsAndReadOldOnes() {
        val n = FlightNotes(rating = SelfRating(2, 4, 3), site = "Kerio View", wingName = "Iota", text = "Windy")
        assertEquals(n, FlightFiles.notesFrom(JSONObject(FlightFiles.notesJson(n).toString())))
        val old = FlightFiles.notesFrom(JSONObject("""{"rating":{"stress":2,"confidence":4,"fatigue":3,"text":""},"voiceNotes":[],"annotations":[]}"""))
        assertNull(old.site)
        assertNull(old.wingName)
        assertEquals("", old.text)
        // "Looked up, nothing near" is kept apart from "not looked up".
        assertEquals("", FlightFiles.notesFrom(JSONObject(FlightFiles.notesJson(FlightNotes(site = "")).toString())).site)
    }

    private fun samples(lat: Double, lon: Double) = (0 until 120).map { i ->
        Sample(dec2026 + i * 1000L, lat + i * 1e-5, lon, 2000.0 + i, 1990.0 + i, 9f, 1f, null)
    }

    @Test fun indexFillsTheSiteOnceAndReadsTheWing() {
        val root = Files.createTempDirectory("logbook").toFile()
        try {
            val dir = File(root, "20261224-100000")
            val wing = Wing(make = "Advance", model = "Iota 2", size = "26", generic = false)
            FlightFiles.write(dir, dir.name, samples(0.6731, 35.5081), emptyList(), meta = FlightMeta(app = "t", wing = wing), pilot = "Anna")
            val sites = listOf(site("Kerio View", 0.6730, 35.5080))
            val first = LogbookIndex.build(root, sites, emptyList()).single()
            assertEquals("Kerio View", first.site)
            assertEquals("Advance Iota 2 26", first.wing)
            assertFalse(first.imported)
            assertEquals("Kerio View", FlightFiles.readNotes(dir).site)
            // Stored: a later load with no Atlas keeps it.
            LogbookIndex.clear()
            assertEquals("Kerio View", LogbookIndex.build(root, null, emptyList()).single().site)
            // An edit wins over the meta wing; an imported flight is marked.
            FlightFiles.updateNotes(dir) { it.copy(wingName = "Borrowed wing", text = "Note") }
            File(dir, FlightFiles.META).writeText(JSONObject(File(dir, FlightFiles.META).readText()).put("source", "import").toString())
            LogbookIndex.clear()
            val edited = LogbookIndex.build(root, sites, emptyList()).single()
            assertEquals("Borrowed wing", edited.wing)
            assertEquals("Note", edited.text)
            assertTrue(edited.imported)
        } finally {
            root.deleteRecursively()
            LogbookIndex.clear()
        }
    }

    @Test fun indexWithoutTheAtlasLeavesTheSiteForLater() {
        val root = Files.createTempDirectory("logbook").toFile()
        try {
            val dir = File(root, "20261224-100000")
            FlightFiles.write(dir, dir.name, samples(0.6731, 35.5081), emptyList())
            assertEquals("", LogbookIndex.build(root, null, emptyList()).single().site)
            assertNull(FlightFiles.readNotes(dir).site)
            assertEquals("", LogbookIndex.build(root, emptyList(), emptyList()).single().site)
            assertEquals("", FlightFiles.readNotes(dir).site)
        } finally {
            root.deleteRecursively()
            LogbookIndex.clear()
        }
    }

    @Test fun igcHeaderHasPilotAndGliderAndStillChecks() {
        val text = Igc.write(samples(46.0, 8.0), pilot = "Zoë Müller\r\nHFX", glider = "Advance Iota 2 26")
        val lines = text.split("\r\n")
        assertTrue(lines.contains("HFPLTPILOTINCHARGE:Zoe MullerHFX"))
        assertTrue(lines.contains("HFGTYGLIDERTYPE:Advance Iota 2 26"))
        assertTrue(lines.contains("HFGIDGLIDERID:"))
        assertTrue(IgcCheck.check(text).ok)
        assertEquals("Pilot", Igc.pilotOf("  "))
        assertEquals("Paraglider", Igc.gliderOf(Wing()))
        assertEquals("Paraglider", Igc.gliderOf(null))
        assertEquals("Ozone Rush 6", Igc.gliderOf(Wing(make = "Ozone", model = "Rush 6", generic = false)))
    }

    @Test fun sharingRewritesOnlyGarudsOwnFiles() {
        val old = Igc.write(samples(46.0, 8.0)) // an older Garud file: "Pilot", "Paraglider"
        val shared = Igc.withHeader(old, "Anna K", "Ozone Rush 6")
        assertTrue(shared.contains("HFPLTPILOTINCHARGE:Anna K\r\n"))
        assertTrue(shared.contains("HFGTYGLIDERTYPE:Ozone Rush 6\r\n"))
        assertEquals(1, shared.split("HFGIDGLIDERID:").size - 1)
        assertTrue(IgcCheck.check(shared).ok)
        assertEquals(old.split("\r\n").filter { it.startsWith("B") }, shared.split("\r\n").filter { it.startsWith("B") })
        // A file from another logger is never touched.
        val foreign = "AXCTXCTrack\r\nHFDTE241226\r\nHFPLTPILOTINCHARGE:Someone\r\nB1000004600000N00800000EA0200002000\r\nGABCDEF\r\n"
        assertEquals(foreign, Igc.withHeader(foreign, "Anna K", "Ozone Rush 6"))
        // An older file without HFGIDGLIDERID gets one; running twice changes nothing more.
        val noId = old.replace("HFGIDGLIDERID:\r\n", "")
        val once = Igc.withHeader(noId, "Anna K", "Ozone Rush 6")
        assertEquals(once, Igc.withHeader(once, "Anna K", "Ozone Rush 6"))
        assertTrue(once.contains("HFGIDGLIDERID:\r\n"))
    }
}
