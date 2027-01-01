package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlyKind
import com.paraglidingatlas.garud.data.FlyPlace
import com.paraglidingatlas.garud.data.Flyable
import com.paraglidingatlas.garud.data.LandingReach
import com.paraglidingatlas.garud.data.OsmSite
import com.paraglidingatlas.garud.data.OsmSites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 12: sites everywhere, from OpenStreetMap. */
class Step12Test {
    private fun sample() = javaClass.classLoader!!.getResource("overpass_sites_interlaken.json")!!.readText()
    private val interlaken = 46.686 to 7.863

    @Test fun readsARealOverpassAnswer() {
        val all = OsmSites.fromOverpass(sample())
        // 24 things carry the sport tag round Interlaken: 14 take-offs, of which one is a hang-glider ramp, and
        // 5 landings. The shops and schools ("Paragliding Interlaken", "Hang Gliding Interlaken") are left out.
        assertEquals(13, all.count { it.takeoff })
        assertEquals(5, all.count { !it.takeoff })
        assertFalse(all.any { it.name.contains("Delta") && it.takeoff })
        assertFalse(all.any { it.name == "Paragliding Interlaken" })
        val a = all.single { it.name == "Amisbühl" }
        assertTrue(a.takeoff); assertEquals(1340.0, a.altM, 0.1); assertEquals(listOf("SE"), a.facing)
        assertEquals(46.7024164, a.lat, 1e-6)
        // Marked with free_flying:takeoff=yes and direction:ideal instead of the usual tags.
        val b = all.single { it.name == "Beatenberg" }
        assertTrue(b.takeoff); assertEquals(listOf("SSE"), b.facing); assertEquals(1340.0, b.altM, 0.1)
        // "W, E" with a space, and a height with no unit.
        val g = all.single { it.name == "Landeplatz Grund" }
        assertFalse(g.takeoff); assertEquals(listOf("W", "E"), g.facing); assertEquals(950.0, g.altM, 0.1)
        // No height given.
        assertTrue(all.single { it.name == "Startplatz Niederhorn Gleitschirm" }.altM.isNaN())
    }

    @Test fun closedPrivateAndNamelessAreLeftOut() {
        fun el(tags: String) = """{"type":"node","id":1,"lat":46.0,"lon":7.0,"tags":{"sport":"free_flying",$tags}}"""
        fun n(tags: String) = OsmSites.fromOverpass("""{"elements":[${el(tags)}]}""").size
        assertEquals(1, n(""""free_flying:site":"takeoff","name":"A""""))
        assertEquals(0, n(""""free_flying:site":"takeoff""""))
        assertEquals(0, n(""""free_flying:site":"takeoff","name":"A","status":"closed""""))
        assertEquals(0, n(""""free_flying:site":"takeoff","name":"A","access":"private""""))
        assertEquals(0, n(""""free_flying:site":"takeoff","name":"A","free_flying:paragliding":"no""""))
        assertEquals(0, n(""""name":"A school""""))
        assertEquals(1, n(""""free_flying:site":"landing","name":"A","free_flying:hanggliding":"yes""""))
    }

    @Test fun theSavedFormComesBackTheSame() {
        val all = OsmSites.fromOverpass(sample())
        val back = OsmSites.fromJson(org.json.JSONArray(OsmSites.toJson(all).toString()))
        assertEquals(all.size, back.size)
        for (i in all.indices) {
            assertEquals(all[i].copy(altM = 0.0), back[i].copy(altM = 0.0))
            assertEquals(all[i].altM.isNaN(), back[i].altM.isNaN())
        }
    }

    @Test fun takeOffsNearbyJoinFlyableForYouOncePerPlace() {
        val osm = OsmSites.fromOverpass(sample())
        // The pilot already has Amisbühl from the logbook.
        val own = listOf(FlyPlace("My Amisbühl", 46.7025, 7.8225, 1340.0, FlyKind.LOGBOOK))
        val add = OsmSites.forFlyable(osm, own, interlaken)
        assertTrue(add.all { it.kind == FlyKind.OSM })
        // Amisbühl (19 m away) and Amisbühl Oben (740 m) are that place: neither is added. Beatenberg is 2 km on.
        assertFalse(add.any { it.name.startsWith("Amisbühl") })
        assertTrue(add.any { it.name == "Beatenberg" })
        assertTrue(add.any { it.name == "Hohwald" })
        assertEquals("faces S", add.first { it.name == "Hohwald" }.note)
        // Nearest first, landings never.
        assertFalse(add.any { it.name.contains("Lande") })
        val d = add.map { com.paraglidingatlas.garud.data.Stats.haversine(interlaken.first, interlaken.second, it.lat, it.lon) }
        assertEquals(d.sorted(), d)
        // With no position there is nothing to be near to.
        assertTrue(OsmSites.forFlyable(osm, own, null).isEmpty())
        // The pilot's own places come first and the whole stays within one forecast request.
        val all = Flyable.withOsm(own, osm, interlaken)
        assertEquals("My Amisbühl", all.first().name)
        assertTrue(all.size <= Flyable.MAX_PLACES)
    }

    @Test fun landingsJoinTheFieldsInReach() {
        val osm = OsmSites.fromOverpass(sample())
        val f = LandingReach.fields(emptyList(), emptyList(), emptyList(), osm)
        assertEquals(5, f.size)
        assertTrue(f.any { it.name == "Gleitschirmlandeplatz Höhematte" })
        assertFalse(f.any { it.name == "Hohwald" })
        // From 1,600 m over Interlaken (ground about 570 m) the Höhematte is in reach when terrain gives its height.
        val r = LandingReach.from(46.70, 7.85, 1600.0, 10.0, 1.0, null, f) { _, _ -> 570.0 }
        assertTrue(r.first { it.field.name == "Gleitschirmlandeplatz Höhematte" }.ok)
    }

    @Test fun theQuestion() {
        val q = OsmSites.query(46.68, 7.86, 100_000)
        assertTrue(q.contains("nwr[\"sport\"~\"free_flying\"](around:100000,46.68000,7.86000)") && q.contains("out center tags"))
    }

    @Test fun aNodeAndAWayWithTheSameNumberStayTwo() {
        val body = """{"elements":[{"type":"node","id":7,"lat":46.0,"lon":7.0,"tags":{"free_flying:site":"takeoff","name":"A"}},
            {"type":"way","id":7,"center":{"lat":46.1,"lon":7.0},"tags":{"free_flying:site":"landing","name":"B"}}]}"""
        val all = OsmSites.fromOverpass(body)
        assertEquals(2, all.map { it.id }.toSet().size)
        assertEquals(46.1, all[1].lat, 1e-9)
        assertEquals(OsmSite(29, "B", 46.1, 7.0, Double.NaN, false, emptyList()).id, all[1].id)
    }
}
