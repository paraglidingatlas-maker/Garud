package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DataAge
import com.paraglidingatlas.garud.data.Daylight
import com.paraglidingatlas.garud.data.EmFix
import com.paraglidingatlas.garud.data.EmergencyAdvice
import com.paraglidingatlas.garud.data.EmergencyNumbers
import com.paraglidingatlas.garud.data.EmergencyPlaces
import com.paraglidingatlas.garud.data.EmergencyPos
import com.paraglidingatlas.garud.data.LandingField
import com.paraglidingatlas.garud.data.RoadKind
import com.paraglidingatlas.garud.data.ShelterKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Step 24: the Emergency page. Step 23, second part: the age of saved data. */
class Step24Test {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    /** On the slope under Beatenberg, above Lake Thun. */
    private val here = EmFix(46.7105, 7.8100, 1350.0, 13.0, 1_000_000L)

    @Test fun positionIsWrittenForReadingOut() {
        assertEquals("46.71050° N", EmergencyPos.lat(46.7105))
        assertEquals("7.81000° E", EmergencyPos.lon(7.81))
        // South and west carry a letter, never a minus that gets lost on the phone.
        assertEquals("33.92490° S", EmergencyPos.lat(-33.9249))
        assertEquals("103.70000° W", EmergencyPos.lon(-103.7))
        assertEquals("46° 42' 37.8\" N", EmergencyPos.dms(46.7105, true))
        assertEquals("7° 48' 36.0\" E", EmergencyPos.dms(7.81, false))
        // Seconds that round up to sixty carry over.
        assertEquals("10° 00' 00.0\" E", EmergencyPos.dms(9.99999999, false))
        assertEquals("4 6 point 7 1 0 5 0", EmergencyPos.digits(46.7105))
        val said = EmergencyPos.spoken(here)
        assertTrue(said, said.contains("Latitude 4 6 point 7 1 0 5 0 north") && said.contains("east") && said.contains("1350 metres"))
        val text = EmergencyPos.text(here)
        assertTrue(text.contains("46.71050° N, 7.81000° E") && text.contains("maps.google.com/?q=46.71050,7.81000") && text.contains("13 m"))
    }

    @Test fun aPositionSaysWhenItIsOld() {
        assertNull(EmergencyPos.age(here, here.timeMs + 5_000))
        assertEquals("45 s old", EmergencyPos.age(here, here.timeMs + 45_000))
        assertEquals("12 min old", EmergencyPos.age(here, here.timeMs + 12 * 60_000))
        assertEquals("3 h old", EmergencyPos.age(here, here.timeMs + 3 * 3_600_000L + 5))
    }

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(y, mo - 1, d, h, mi)
    }.timeInMillis

    @Test fun daylightAtMidsummerAndInThePolarNight() {
        // Interlaken, 21 June 2026: sunrise about 03:35 UTC, sunset about 19:28 UTC.
        val noon = utc(2026, 6, 21, 12, 0)
        val sun = Daylight.of(46.69, 7.86, noon)!!
        assertEquals(utc(2026, 6, 21, 3, 35).toDouble(), sun.riseMs.toDouble(), 6 * 60_000.0)
        assertEquals(utc(2026, 6, 21, 19, 28).toDouble(), sun.setMs.toDouble(), 6 * 60_000.0)
        val day = Daylight.line(46.69, 7.86, noon)!!
        assertTrue(day.text, day.text.startsWith("Sunset in 7 h")); assertFalse(day.warn)
        val late = Daylight.line(46.69, 7.86, utc(2026, 6, 21, 19, 0))!!
        assertTrue(late.text, late.text.startsWith("Sunset in 2") && late.warn)
        val night = Daylight.line(46.69, 7.86, utc(2026, 6, 21, 22, 0))!!
        assertTrue(night.text, night.text.startsWith("Dark. Sunrise in 5 h") && night.warn)
        // Tromsø in December has no sunrise: nothing is claimed.
        assertNull(Daylight.of(69.65, 18.96, utc(2026, 12, 21, 11, 0)))
    }

    @Test fun readsRealRoadsAndHuts() {
        val roads = EmergencyPlaces.roadsFromOverpass(res("overpass_roads_beatenberg.json"))
        assertTrue(roads.count { it.kind == RoadKind.ROAD } >= 15)
        assertTrue(roads.count { it.kind == RoadKind.TRACK } >= 30)
        assertTrue(roads.any { it.name == "Beatenbergstrasse" })
        val huts = EmergencyPlaces.sheltersFromOverpass(res("overpass_huts_beatenberg.json"))
        val suls = huts.single { it.name == "Suls-Lobhornhütte" }
        assertEquals(ShelterKind.HUT, suls.kind); assertEquals(1955.0, suls.eleM!!, 0.1); assertEquals("+41 79 656 53 20", suls.phone)
        assertEquals(ShelterKind.SHELTER, huts.single { it.name == "See-Egg" }.kind)
        // A node and a way never share an id.
        assertEquals(huts.size, huts.map { it.id }.toSet().size)
        // The saved form gives the same back, to the metre.
        val again = EmergencyPlaces.roadsFromJson(EmergencyPlaces.roadsToJson(roads))
        assertEquals(roads.size, again.size)
        assertEquals(roads[0].pts[0], again[0].pts[0], 1e-5); assertEquals(roads[0].kind, again[0].kind); assertEquals(roads[0].name, again[0].name)
        val hutsAgain = EmergencyPlaces.sheltersFromJson(EmergencyPlaces.sheltersToJson(huts))
        assertEquals(huts.map { it.name to it.phone }, hutsAgain.map { it.name to it.phone })
        assertEquals(1955.0, hutsAgain.single { it.name == "Suls-Lobhornhütte" }.eleM!!, 0.1)
        assertNull(hutsAgain.single { it.name == "See-Egg" }.eleM)
    }

    @Test fun privateWaysAndRuinsAreLeftOut() {
        val body = """{"elements":[
            {"type":"way","id":1,"tags":{"highway":"residential","access":"private"},"geometry":[{"lat":46.0,"lon":7.0},{"lat":46.001,"lon":7.0}]},
            {"type":"way","id":2,"tags":{"highway":"path"},"geometry":[{"lat":46.0,"lon":7.0},{"lat":46.001,"lon":7.0}]},
            {"type":"way","id":3,"tags":{"highway":"secondary","tunnel":"yes"},"geometry":[{"lat":46.0,"lon":7.0},{"lat":46.001,"lon":7.0}]},
            {"type":"way","id":4,"tags":{"highway":"secondary","ref":"N6"},"geometry":[{"lat":46.0,"lon":7.0},{"lat":46.001,"lon":7.0}]}]}"""
        val roads = EmergencyPlaces.roadsFromOverpass(body)
        assertEquals(listOf("N6"), roads.map { it.name })
        val huts = EmergencyPlaces.sheltersFromOverpass("""{"elements":[
            {"type":"node","id":1,"lat":46.0,"lon":7.0,"tags":{"tourism":"alpine_hut","name":"Old","ruins":"yes"}},
            {"type":"node","id":2,"lat":46.0,"lon":7.0,"tags":{"tourism":"alpine_hut","name":"Shut","access":"private"}},
            {"type":"node","id":3,"lat":46.0,"lon":7.0,"tags":{"amenity":"shelter","shelter_type":"basic_hut","name":"Open","ele":"1 820,5"}},
            {"type":"node","id":4,"lat":46.0,"lon":7.0,"tags":{"tourism":"hotel","name":"Hotel"}}]}""")
        assertEquals(listOf("Open"), huts.map { it.name })
    }

    @Test fun nearestRoadFieldAndHut() {
        val roads = EmergencyPlaces.roadsFromOverpass(res("overpass_roads_beatenberg.json"))
        val huts = EmergencyPlaces.sheltersFromOverpass(res("overpass_huts_beatenberg.json"))
        val fields = listOf(LandingField("Lehn", 46.6849, 7.8494, 566.0, true), LandingField("Far away", 47.5, 9.0, 400.0, false))
        val help = EmergencyPlaces.help(here, roads, huts, fields)
        val road = help.first()
        assertEquals("Nearest road", road.title)
        assertTrue("a road within 1.2 km, got ${road.distM}", road.distM < 1200)
        // The point is on the road, not just one of its corners: it is nearer than every corner of that road.
        val field = help.single { it.title == "Landing field" }
        assertEquals("Lehn", field.name)
        assertEquals(4100.0, field.distM, 300.0)
        assertEquals(-784.0, field.climbM!!, 0.5)
        // South-east and far below: about an hour and a half down.
        assertEquals("SE", com.paraglidingatlas.garud.data.compass(field.bearing))
        assertTrue(field.walkMin!! in 120..160)
        val hut = help.first { it.title == "Mountain hut" }
        assertEquals("Hubelhuus Beatenberg", hut.name)
        assertEquals(3, help.count { it.title == "Mountain hut" || it.title == "Open shelter" })
        val line = EmergencyPlaces.line(field)
        assertTrue(line, line.startsWith("4.") && line.contains("km SE") && line.contains("780 m down") && line.contains("h on foot"))
    }

    @Test fun nearestPointLiesOnTheRoad() {
        val body = """{"elements":[{"type":"way","id":9,"tags":{"highway":"tertiary","name":"Long"},
            "geometry":[{"lat":46.0,"lon":7.0},{"lat":46.0,"lon":7.1}]}]}"""
        val roads = EmergencyPlaces.roadsFromOverpass(body)
        // 500 m north of the middle of a 7.7 km road: the nearest point is the middle, not an end.
        val n = EmergencyPlaces.nearest(roads, 46.0045, 7.05)!!
        assertEquals(500.0, n.distM, 15.0)
        assertEquals(7.05, n.lon, 1e-4); assertEquals(46.0, n.lat, 1e-4)
        assertNull(EmergencyPlaces.nearest(roads, 46.0, 7.0, RoadKind.TRACK))
    }

    @Test fun walkingTimeIsARoughGuide() {
        assertEquals(20, EmergencyPlaces.walkMin(1000.0, null))
        // A kilometre with 400 m to climb is an hour more.
        assertEquals(80, EmergencyPlaces.walkMin(1000.0, 400.0))
        assertEquals(5, EmergencyPlaces.walkMin(50.0, 0.0))
        assertNull(EmergencyPlaces.walkMin(30_000.0, 0.0))
    }

    @Test fun everyCountryHasAMainNumberAndPlainLines() {
        assertTrue(EmergencyNumbers.codes.size >= 10)
        for (code in EmergencyNumbers.codes) {
            val c = EmergencyNumbers.of(code)
            assertTrue(code, c.known && c.main.all { it.isDigit() } && c.main.length in 3..4)
            for (l in c.lines) {
                assertTrue("$code ${l.number}", l.number.isNotBlank() && l.number.all { it.isDigit() || it == ' ' || it == '+' })
                assertTrue("$code ${l.number}", l.label.isNotBlank())
            }
            assertEquals(code, code.lowercase())
        }
        // A country Garud has not checked gets 112 and says so.
        val other = EmergencyNumbers.of("xx")
        assertEquals("112", other.main); assertFalse(other.known); assertTrue(other.lines.isEmpty())
        assertEquals("112", EmergencyNumbers.of("NO").main)
    }

    @Test fun adviceIsShortAndCarriesNoMedicalClaims() {
        val cards = EmergencyAdvice.cards()
        assertEquals(cards.size, cards.map { it.key }.toSet().size)
        assertTrue(cards.any { it.key == "tree" } && cards.any { it.key == "water" } && cards.any { it.key == "signal" })
        for (c in cards) {
            assertTrue(c.key, c.lines.size in 3..6)
            for (l in c.lines) assertTrue(l, l.length <= 190 && !l.contains("—"))
        }
    }

    @Test fun savedDataSaysItsAge() {
        val now = 100L * 86_400_000L
        assertNull(DataAge.days(null, now))
        assertEquals(0, DataAge.days(now - 3_600_000L, now))
        assertEquals(12, DataAge.days(now - 12 * 86_400_000L, now))
        assertEquals("today", DataAge.ago(0)); assertEquals("yesterday", DataAge.ago(1)); assertEquals("12 days ago", DataAge.ago(12))
        assertFalse(DataAge.old(28)); assertTrue(DataAge.old(29)); assertFalse(DataAge.old(null))
    }

    @Test fun theSignalToneIsLoudAndDoesNotClick() {
        val pcm = com.paraglidingatlas.garud.data.DistressTone.pcm(1500)
        assertEquals(66_150, pcm.size)
        assertEquals(0, pcm.first().toInt()); assertTrue(kotlin.math.abs(pcm.last().toInt()) < 200)
        assertTrue(pcm.maxOf { it.toInt() } > 30_000)
        // 3 kHz: 3,000 upward zero crossings a second.
        val ups = (1 until 44_100).count { pcm[it - 1] < 0 && pcm[it] >= 0 }
        assertEquals(3000.0, ups.toDouble(), 5.0)
    }
}
