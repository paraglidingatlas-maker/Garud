package com.paraglidingatlas.garud

// Wave 4 review fixes: live score start fallback, stale position, guide size cap, site notes and dates.

import com.paraglidingatlas.garud.data.AtlasJson
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteStore
import com.paraglidingatlas.garud.record.XcWatch
import com.paraglidingatlas.garud.ui.SiteDates
import com.paraglidingatlas.garud.ui.sitesNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

class Wave4FixXcTest {
    @Test fun liveScoreStartsAtTakeOffWhenThereIsOne() {
        assertEquals(100_000L - XcWatch.BEFORE_TAKEOFF_MS, XcWatch.scoreFrom(100_000L, 0L, 50_000L))
        // The take-off wins over the fallback even after a long track.
        assertEquals(600_000L - XcWatch.BEFORE_TAKEOFF_MS, XcWatch.scoreFrom(600_000L, 0L, 900_000L))
    }

    @Test fun liveScoreFallsBackToFirstFixAfterTwoMinutes() {
        assertNull(XcWatch.scoreFrom(null, null, null))
        assertNull(XcWatch.scoreFrom(null, 10_000L, 10_000L + XcWatch.FALLBACK_AFTER_MS - 1))
        assertEquals(10_000L, XcWatch.scoreFrom(null, 10_000L, 10_000L + XcWatch.FALLBACK_AFTER_MS))
    }

    @Test fun positionOlderThanAnHourIsStale() {
        val now = 10L * 24 * 3600 * 1000
        assertTrue(SiteGeo.isFresh(now - 5 * 60_000, now))
        assertTrue(SiteGeo.isFresh(now - SiteGeo.FRESH_MS, now))
        assertFalse(SiteGeo.isFresh(now - SiteGeo.FRESH_MS - 1, now))
        assertFalse(SiteGeo.isFresh(now - 3L * 24 * 3600 * 1000, now))
        assertFalse(SiteGeo.isFresh(0, now))
        assertTrue(SiteGeo.isFresh(now + 1000, now))
    }

    @Test fun guideDownloadIsCapped() {
        assertEquals(1L shl 20, SiteStore.MAX_BYTES)
        assertEquals("héllo", SiteStore.readCapped(ByteArrayInputStream("héllo".toByteArray()), 100))
        val exact = ByteArray(20_000) { 'a'.code.toByte() }
        assertEquals(20_000, SiteStore.readCapped(ByteArrayInputStream(exact), 20_000).length)
        try {
            SiteStore.readCapped(ByteArrayInputStream(ByteArray(20_001)), 20_000)
            fail("over the cap")
        } catch (e: IOException) { /* expected */ }
    }

    @Test fun sitesNoteFollowsChecked() {
        val bundled = AtlasJson.parse(File("src/main/assets/sites/atlas.json").readText())
        val sites = bundled.sites
        val none = sites.map { it.copy(checked = false) }
        val all = sites.map { it.copy(checked = true) }
        val some = none.mapIndexed { i, s -> if (i == 0) s.copy(checked = true) else s }
        assertTrue(sitesNote(none).contains("Not yet checked"))
        assertFalse(sitesNote(all).contains("not yet", ignoreCase = true))
        assertTrue(sitesNote(some).contains("Some sites"))
    }

    @Test fun guideDatesReadAsDayMonthYear() {
        assertEquals("24 Dec 2026", SiteDates.day("2026-12-24"))
        assertEquals("3 Jan 2027", SiteDates.day("2027-01-03"))
        assertEquals("soon", SiteDates.day("soon"))
    }

    @Test fun bundledGuideUsesSpaceThousands() {
        val a = File("src/main/assets/sites/atlas.json").readText()
        val b = File("../web/sites/atlas.json").readText()
        assertEquals(a, b)
        assertFalse(Regex("[0-9],[0-9]{3}").containsMatchIn(a))
    }
}
