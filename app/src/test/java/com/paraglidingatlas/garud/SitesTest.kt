package com.paraglidingatlas.garud

// Wave 4, P3: the site guide data, version choice, nearest-site sort and wind sectors.

import com.paraglidingatlas.garud.data.AtlasJson
import com.paraglidingatlas.garud.data.HazardKind
import com.paraglidingatlas.garud.data.SiteChoice
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteWind
import com.paraglidingatlas.garud.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SitesTest {
    private val bundledFile = File("src/main/assets/sites/atlas.json")
    private val bundledText get() = bundledFile.readText()
    private val atlas get() = AtlasJson.parse(bundledText)

    @Test fun bundledGuideParsesAndEverySiteIsComplete() {
        val a = atlas
        assertTrue(a.version >= 1)
        assertTrue(a.sites.size >= 3)
        for (s in a.sites) {
            assertTrue(s.id, s.name.isNotBlank())
            assertNotNull(s.id, a.region(s.regionId))
            assertTrue("${s.id} needs a take-off or a note", s.takeoffs.isNotEmpty() || s.coordsNote.isNotBlank())
            // Nothing is checked until the Atlas guide has been there.
            assertFalse("${s.id} must not be marked checked", s.checked)
            assertTrue("${s.id} needs a source", s.source.isNotBlank())
            (s.takeoffs + s.landings).forEach { p ->
                assertFalse("${s.id} ${p.name} height", p.alt.isNaN())
                // Rounded to 4 decimals.
                assertEquals(p.lat, Math.round(p.lat * 1e4) / 1e4, 1e-12)
                assertEquals(p.lon, Math.round(p.lon * 1e4) / 1e4, 1e-12)
            }
            if (s.takeoffs.isNotEmpty() || s.landings.isNotEmpty()) assertTrue("${s.id} uses outside data: needs a credit", s.credit.isNotBlank())
        }
        val urls = a.regions.flatMap { r -> listOf(r.tour) + r.episodes.map { it.url } + r.sites.flatMap { s -> s.episodes.map { it.url } } }
            .filter { it.isNotEmpty() }
        assertTrue(urls.isNotEmpty())
        urls.forEach { assertTrue(it, it.startsWith("https://")) }
        // The three tour destinations are there, and Kazakhstan and Peru only as "coming soon".
        listOf("kerio-valley", "bir-billing", "panchgani").forEach { assertNotNull(it, a.site(it)) }
        listOf("kazakhstan", "peru").forEach { assertTrue(a.region(it)!!.comingSoon); assertTrue(a.region(it)!!.sites.isEmpty()) }
        // No tour dates in the app: none of the text names a year of a departure.
        assertFalse(bundledText.contains("2028"))
        assertFalse(bundledText.contains("—"))
    }

    @Test fun publishedCopyMatchesTheBundledOne() {
        val web = File("../web/sites/atlas.json")
        assertTrue(web.exists())
        assertEquals(bundledText, web.readText())
    }

    @Test fun brokenOrUnsafeGuidesAreRefused() {
        assertNull(AtlasJson.parseOrNull(null))
        assertNull(AtlasJson.parseOrNull("<html>404</html>"))
        assertNull(AtlasJson.parseOrNull(bundledText.substring(0, bundledText.length / 2)))
        assertNull(AtlasJson.parseOrNull("""{"version":0,"regions":[{"id":"a","name":"A"}]}"""))
        assertNull(AtlasJson.parseOrNull("""{"version":2,"regions":[]}"""))
        assertNull(AtlasJson.parseOrNull("""{"version":2,"regions":[{"id":"a","name":"A","tour":"http://example.com"}]}"""))
        // A site without any position at all.
        assertNull(AtlasJson.parseOrNull("""{"version":2,"regions":[{"id":"a","name":"A","sites":[{"id":"s","name":"S"}]}]}"""))
        // Out of range.
        assertNull(AtlasJson.parseOrNull("""{"version":2,"regions":[{"id":"a","name":"A","sites":[{"id":"s","name":"S",
            "takeoffs":[{"name":"T","lat":95,"lon":10,"alt":100}]}]}]}"""))
        // Checked defaults to false and unknown hazard kinds read as "other".
        val g = AtlasJson.parse("""{"version":3,"regions":[{"id":"a","name":"A","sites":[{"id":"s","name":"S","area":{"lat":1,"lon":2},
            "hazards":[{"kind":"volcano","text":"Hot"}]}]}]}""")
        assertFalse(g.site("s")!!.checked)
        assertEquals(HazardKind.OTHER, g.site("s")!!.hazards[0].kind)
    }

    @Test fun newerRemoteWinsAndBrokenRemoteIsIgnored() {
        val bundled = atlas
        val newer = AtlasJson.parse(bundledText.replaceFirst("\"version\": ${bundled.version}", "\"version\": ${bundled.version + 1}"))
        assertEquals(bundled.version + 1, newer.version)
        assertSame(newer, SiteChoice.choose(bundled, newer))
        val older = AtlasJson.parse(bundledText.replaceFirst("\"version\": ${bundled.version}", "\"version\": ${bundled.version}"))
        assertSame(bundled, SiteChoice.choose(bundled, older))
        assertSame(bundled, SiteChoice.choose(bundled, AtlasJson.parseOrNull("not json")))
        // Once a day at most.
        val day = SiteChoice.DAY_MS
        assertTrue(SiteChoice.shouldFetch(0, 1000))
        assertFalse(SiteChoice.shouldFetch(1000, 1000 + day - 1))
        assertTrue(SiteChoice.shouldFetch(1000, 1000 + day))
        assertTrue(SiteChoice.shouldFetch(5 * day, day)) // clock went back
    }

    @Test fun nearestFirstAndYouAreAt() {
        val a = atlas
        val kerio = a.site("kerio-valley")!!.takeoffs.first()
        // A point in Iten, a couple of kilometres from the take-off.
        val near = SiteGeo.nearest(a.sites, 0.673, 35.508)
        assertEquals("kerio-valley", near.first().site.id)
        assertTrue(near.zipWithNext().all { (x, y) -> x.distanceM <= y.distanceM })
        assertEquals(Stats.haversine(0.673, 35.508, kerio.lat, kerio.lon), near.first().distanceM, 1e-6)
        assertEquals("kerio-valley", SiteGeo.atSite(a.sites, 0.673, 35.508)?.id)
        // Bir town: Bir Billing first, Panchgani next of the Indian sites.
        val bir = SiteGeo.nearest(a.sites, 32.04, 76.71)
        assertEquals("bir-billing", bir[0].site.id)
        assertEquals("panchgani", bir[1].site.id)
        // Nairobi is more than 15 km from every site.
        assertNull(SiteGeo.atSite(a.sites, -1.286, 36.817))
        assertEquals("850 m", SiteGeo.distanceText(870.0))
        assertEquals("12 km", SiteGeo.distanceText(12_400.0))
        assertEquals("1,240 km", SiteGeo.distanceText(1_240_400.0))
    }

    @Test fun windSectors() {
        assertEquals(90.0, SiteWind.centreDeg("E")!!, 0.0)
        assertEquals(22.5, SiteWind.centreDeg("nne")!!, 0.0)
        assertNull(SiteWind.centreDeg("X"))
        assertTrue(SiteWind.inSectors(100.0, listOf("E")))
        assertTrue(SiteWind.inSectors(112.5, listOf("E"))) // edge
        assertFalse(SiteWind.inSectors(113.0, listOf("E")))
        // Across north.
        assertTrue(SiteWind.inSectors(350.0, listOf("N")))
        assertTrue(SiteWind.inSectors(10.0, listOf("N")))
        assertFalse(SiteWind.inSectors(30.0, listOf("N")))
        // Sixteen-point names are narrower.
        assertTrue(SiteWind.inSectors(30.0, listOf("NNE")))
        assertFalse(SiteWind.inSectors(35.0, listOf("NNE")))
        assertEquals(337.5 to 45.0, SiteWind.wedge("N"))
        assertEquals(10.0, SiteWind.angleBetween(355.0, 5.0), 1e-9)
        assertFalse(SiteWind.inSectors(90.0, emptyList()))
    }

    @Test fun siteScreensSurviveTheBackStack() {
        val w = com.paraglidingatlas.garud.data.WeatherPlace("Kerio Valley", 0.6568, 35.5112, 2340.0)
        for (s in listOf(com.paraglidingatlas.garud.ui.Screen.Sites, com.paraglidingatlas.garud.ui.Screen.Site("bir-billing"),
            com.paraglidingatlas.garud.ui.Screen.WeatherAt(w))) {
            assertEquals(s, com.paraglidingatlas.garud.ui.Screen.parse(s.key))
        }
        val noHeight = com.paraglidingatlas.garud.ui.Screen.WeatherAt(com.paraglidingatlas.garud.data.WeatherPlace("Kijabe Hill area", -0.93, 36.58))
        val back = com.paraglidingatlas.garud.ui.Screen.parse(noHeight.key) as com.paraglidingatlas.garud.ui.Screen.WeatherAt
        assertTrue(back.place.elevM.isNaN())
        assertEquals("Kijabe Hill area", back.place.name)
        // The plain weather screen is unchanged.
        assertSame(com.paraglidingatlas.garud.ui.Screen.Weather, com.paraglidingatlas.garud.ui.Screen.parse("weather"))
    }
}
