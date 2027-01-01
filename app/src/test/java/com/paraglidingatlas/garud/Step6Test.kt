package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cable
import com.paraglidingatlas.garud.data.CableIndex
import com.paraglidingatlas.garud.data.CableKind
import com.paraglidingatlas.garud.data.CableWarner
import com.paraglidingatlas.garud.data.CableWatch
import com.paraglidingatlas.garud.data.Cables
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 6: cables and power lines. */
class Step6Test {
    private fun sample() = javaClass.classLoader!!.getResource("overpass_interlaken.json")!!.readText()

    // A power line running east to west, 1 km north of 46.0 N 7.0 E (0.009 degrees of latitude is 1,002 m).
    private fun line(kind: CableKind = CableKind.POWER) = Cable(1, kind, "", doubleArrayOf(46.009, 6.98, 46.009, 7.02))
    private val flat: (Double, Double) -> Double? = { _, _ -> 500.0 }

    @Test fun readsARealOverpassAnswer() {
        val all = Cables.fromOverpass(sample())
        // 18 ways in the sample; every one is a cable in the air.
        assertEquals(18, all.size)
        assertEquals(10, all.count { it.kind == CableKind.POWER })
        assertEquals(5, all.count { it.kind == CableKind.DRAG })
        assertEquals(3, all.count { it.kind == CableKind.LIFT })
        val car = all.single { it.id == 362735721L }
        assertEquals(CableKind.LIFT, car.kind)
        assertTrue(car.name.startsWith("Privatseilbahn"))
        assertEquals(6, car.size)
        assertEquals(46.6911485, car.lat(0), 1e-7)
    }

    @Test fun stationsPylonsAndBuriedLinesAreNoCables() {
        fun tags(vararg kv: String) = JSONObject().apply { for (i in kv.indices step 2) put(kv[i], kv[i + 1]) }
        assertNull(Cables.kindOf(tags("aerialway", "station")))
        assertNull(Cables.kindOf(tags("aerialway", "pylon")))
        assertNull(Cables.kindOf(tags("power", "cable")))
        assertNull(Cables.kindOf(tags("power", "line", "location", "underground")))
        assertNull(Cables.kindOf(tags("highway", "path")))
        assertEquals(CableKind.MINOR, Cables.kindOf(tags("power", "minor_line")))
        assertEquals(CableKind.DRAG, Cables.kindOf(tags("aerialway", "t-bar")))
        assertEquals(CableKind.LIFT, Cables.kindOf(tags("aerialway", "zip_line")))
    }

    @Test fun theSavedFormComesBackTheSame() {
        val all = Cables.fromOverpass(sample())
        val back = Cables.fromJson(org.json.JSONArray(Cables.toJson(all).toString()))
        assertEquals(all.size, back.size)
        for (i in all.indices) {
            assertEquals(all[i].id, back[i].id); assertEquals(all[i].kind, back[i].kind); assertEquals(all[i].name, back[i].name)
            assertEquals(all[i].size, back[i].size)
            assertEquals(all[i].lat(0), back[i].lat(0), 1e-5); assertEquals(all[i].lon(all[i].size - 1), back[i].lon(back[i].size - 1), 1e-5)
        }
        // About a third of the size of what the server sent.
        assertTrue(Cables.toJson(all).toString().length < sample().length / 2)
    }

    @Test fun onlyCablesReachingTheAreaAreKept() {
        val far = Cable(2, CableKind.POWER, "", doubleArrayOf(47.5, 7.0, 47.6, 7.0))
        assertEquals(listOf(1L), Cables.within(listOf(line(), far), 46.0, 7.0, 60_000.0).map { it.id })
    }

    @Test fun aLowLineAheadIsWarnedAbout() {
        val idx = CableIndex(listOf(line()))
        // Flying north at 10 m/s (it looks 300 m ahead), 245 m from the line, 100 m above flat ground: the line's
        // top is guessed at 60 m.
        val a = CableWatch.ahead(46.0068, 7.0, 600.0, 0.0, 10.0, 0.0, idx, flat)
        assertNotNull(a)
        assertEquals(245.0, a!!.distM, 8.0)
        assertEquals(40.0, a.clearM!!, 1.0)
        // The same place, 200 m above the ground: 140 m over the line, no warning.
        assertNull(CableWatch.ahead(46.0068, 7.0, 700.0, 0.0, 10.0, 0.0, idx, flat))
        // 150 m above the ground is enough in level flight, but sinking 2 m/s the 24 s to the line take 49 m.
        assertNull(CableWatch.ahead(46.0068, 7.0, 650.0, 0.0, 10.0, 0.0, idx, flat))
        assertNotNull(CableWatch.ahead(46.0068, 7.0, 650.0, 0.0, 10.0, -2.0, idx, flat))
        // Climbing is never counted.
        assertNotNull(CableWatch.ahead(46.0068, 7.0, 600.0, 0.0, 10.0, 3.0, idx, flat))
    }

    @Test fun notWhenFlyingAwayTooFarOrAlongside() {
        val idx = CableIndex(listOf(line()))
        assertNull(CableWatch.ahead(46.0068, 7.0, 600.0, 180.0, 10.0, 0.0, idx, flat)) // heading south, away
        assertNull(CableWatch.ahead(46.0036, 7.0, 600.0, 0.0, 10.0, 0.0, idx, flat))   // 600 m: past 30 s at 10 m/s
        assertNotNull(CableWatch.ahead(46.0036, 7.0, 600.0, 0.0, 25.0, 0.0, idx, flat)) // the same at 25 m/s: 750 m of look
        // Flying east 200 m south of the line, parallel to it: not in the way.
        assertNull(CableWatch.ahead(46.0072, 7.0, 600.0, 90.0, 10.0, 0.0, idx, flat))
        // Parallel 30 m south of it: that is meeting it.
        assertNotNull(CableWatch.ahead(46.00873, 7.0, 600.0, 90.0, 10.0, 0.0, idx, flat))
        // Standing still there is no way ahead.
        assertNull(CableWatch.ahead(46.0068, 7.0, 600.0, 0.0, 0.5, 0.0, idx, flat))
    }

    @Test fun aCablewayAcrossAValleyHangsBetweenItsEnds() {
        // A cable car from a valley station at 600 m to a top station at 1,600 m, 2.2 km north to south along 7.0 E.
        val car = Cable(3, CableKind.LIFT, "Test car", doubleArrayOf(46.00, 7.0, 46.02, 7.0))
        val idx = CableIndex(listOf(car))
        // The ground is the valley floor (600 m) everywhere but at the top station.
        val ground: (Double, Double) -> Double? = { la, _ -> if (la > 46.019) 1600.0 else 600.0 }
        // Crossing it halfway, flying east at 1,200 m: 600 m over the valley floor, but the cable is near 1,130 m there.
        val a = CableWatch.ahead(46.01, 6.996, 1200.0, 90.0, 10.0, 0.0, idx, ground)
        assertNotNull(a)
        assertEquals(70.0, a!!.clearM!!, 5.0)
        assertEquals("Test car", a.cable.name)
        // At 1,400 m it is well over it.
        assertNull(CableWatch.ahead(46.01, 6.996, 1400.0, 90.0, 10.0, 0.0, idx, ground))
    }

    @Test fun withNoTerrainNothingIsSaid() {
        assertNull(CableWatch.ahead(46.0068, 7.0, 600.0, 0.0, 10.0, 0.0, CableIndex(listOf(line()))) { _, _ -> null })
    }

    @Test fun theGridFindsOnlyWhatIsNear() {
        val many = (0 until 500).map { i -> Cable(100L + i, CableKind.MINOR, "", doubleArrayOf(45.0 + i * 0.01, 8.0, 45.0 + i * 0.01, 8.05)) } + line()
        val idx = CableIndex(many)
        val near = idx.near(46.0036, 7.0, 46.009, 7.0)
        assertEquals(listOf(1L), near.map { it.id })
        // A long stretch with no point in between is still found in the middle.
        val long = Cable(7, CableKind.POWER, "", doubleArrayOf(46.0, 6.0, 46.0, 8.0))
        assertEquals(listOf(7L), CableIndex(listOf(long)).near(45.999, 7.0, 46.001, 7.0).map { it.id })
    }

    @Test fun theSameCableIsNotRepeatedAtOnce() {
        val w = CableWarner()
        val idx = CableIndex(listOf(line()))
        val a = CableWatch.ahead(46.0068, 7.0, 600.0, 0.0, 10.0, 0.0, idx, flat)!!
        assertTrue(w.shouldWarn(a, 0L))
        assertFalse(w.shouldWarn(a, 30_000L))
        assertTrue(w.shouldWarn(a, 121_000L))
    }

    @Test fun twoQuestionsForAnArea() {
        val q = com.paraglidingatlas.garud.data.CableStore.queries(46.68, 7.86)
        assertEquals(2, q.size)
        assertTrue(q[0].contains("\"power\"=\"line\"") && q[0].contains("aerialway") && q[0].contains("around:60000,46.68000,7.86000"))
        assertTrue(q[1].contains("minor_line") && q[1].contains("around:30000"))
    }
}
