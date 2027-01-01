package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.RainRadar
import com.paraglidingatlas.garud.data.WindStation
import com.paraglidingatlas.garud.data.WindStations
import com.paraglidingatlas.garud.record.SafetyFeed
import com.paraglidingatlas.garud.ui.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 7: live wind stations and the rain radar. */
class Step7Test {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    // The sample was taken at 1798772309 (the newest reading in it).
    private val now = 1798772400_000L

    @Test fun readsARealWindsMobiAnswer() {
        val all = WindStations.parse(res("windsmobi_interlaken.json"))
        assertEquals(6, all.size)
        val h = all.first { it.id == "holfuy-1804" }
        assertEquals("Höhematte", h.name); assertEquals("holfuy.com", h.provider)
        assertEquals(46.68572, h.lat, 1e-6); assertEquals(7.85703, h.lon, 1e-6); assertEquals(630.0, h.altM, 0.1)
        assertEquals(274.0, h.dirDeg, 0.1); assertEquals(13.0, h.avgKmh, 0.01); assertEquals(16.0, h.maxKmh, 0.01)
        assertEquals(1.3, h.tempC!!, 0.01)
        assertEquals(3L, h.ageMin(now))
    }

    @Test fun aStationWithNoReadingOrOutOfOrderIsLeftOut() {
        val body = """[{"_id":"a","short":"A","loc":{"coordinates":[7.0,46.0]},"alt":500,"status":"green"},
            {"_id":"b","short":"B","loc":{"coordinates":[7.0,46.0]},"status":"red","last":{"_id":100,"w-dir":10,"w-avg":5,"w-max":9}},
            {"_id":"c","name":"Long name","loc":{"coordinates":[7.0,46.0]},"status":"green","last":{"_id":100,"w-dir":10,"w-avg":5}}]"""
        val all = WindStations.parse(body)
        assertEquals(listOf("c"), all.map { it.id })
        assertEquals("Long name", all[0].name)
        assertEquals(5.0, all[0].maxKmh, 0.0) // no gust given: the average
        assertTrue(all[0].altM.isNaN())
    }

    private fun st(id: String, dLat: Double, alt: Double, ageMin: Long, avg: Double = 10.0, max: Double = 15.0) =
        WindStation(id, id, 46.0 + dLat, 7.0, alt, "x", now / 1000 - ageMin * 60, 270.0, avg, max)

    @Test fun strengthByTheGust() {
        assertEquals(0, WindStations.level(st("a", 0.0, 0.0, 0, 10.0, 24.0)))
        assertEquals(1, WindStations.level(st("a", 0.0, 0.0, 0, 10.0, 25.0)))
        assertEquals(2, WindStations.level(st("a", 0.0, 0.0, 0, 20.0, 35.0)))
    }

    @Test fun oldReadingsGoGreyThenAway() {
        val all = listOf(st("fresh", 0.0, 500.0, 5), st("stale", 0.0, 500.0, 90), st("gone", 0.0, 500.0, 200))
        assertEquals(listOf("fresh", "stale"), WindStations.shown(all, now).map { it.id })
    }

    @Test fun theStationToSpeakIsNearFreshAndAtAboutTheSameHeight() {
        // 0.01 degrees of latitude is 1.1 km.
        val all = listOf(st("valley", 0.01, 500.0, 5), st("ridge", 0.05, 1900.0, 5), st("old", 0.005, 1800.0, 45), st("far", 0.3, 1800.0, 5))
        // At 2,000 m: the valley station 1,500 m below says little, the nearest is stale, so the ridge one.
        assertEquals("ridge", WindStations.toSpeak(all, 46.0, 7.0, 2000.0, now)!!.id)
        // Low down the valley station is the one.
        assertEquals("valley", WindStations.toSpeak(all, 46.0, 7.0, 800.0, now)!!.id)
        // Nothing fresh within 15 km.
        assertNull(WindStations.toSpeak(listOf(all[2], all[3]), 46.0, 7.0, 2000.0, now))
    }

    @Test fun spokenInThePilotsUnit() {
        val u = Units()
        assertEquals("Wind at Niesen: 19 from west, gusts 23", SafetyFeed.stationWords(u, WindStation("n", "Niesen", 0.0, 0.0, 0.0, "", 0, 261.0, 19.0, 23.0)))
        assertEquals("Wind at Niesen: 12 from north", SafetyFeed.stationWords(u, WindStation("n", "Niesen", 0.0, 0.0, 0.0, "", 0, 5.0, 12.0, 13.0)))
        assertEquals("Wind at Niesen: calm", SafetyFeed.stationWords(u, WindStation("n", "Niesen", 0.0, 0.0, 0.0, "", 0, 5.0, 0.0, 0.3)))
    }

    @Test fun theQuestionAsksOnlyForWhatIsUsed() {
        val u = WindStations.url(46.68, 7.86, 50_000, 80)
        assertTrue(u.startsWith("https://winds.mobi/api/2.3/stations/?near-lat=46.6800&near-lon=7.8600&near-distance=50000&limit=80"))
        assertTrue(u.contains("keys=last.w-max"))
    }

    @Test fun theNewestRadarPictureAndItsTiles() {
        val f = RainRadar.latest(res("rainviewer_index.json"))!!
        assertEquals(1798771800L, f.timeS)
        assertEquals("https://tilecache.rainviewer.com/v2/radar/ae53c85370d2/256/7/66/45/2/1_1.png", f.url(7, 66, 45))
        assertEquals(10L, f.ageMin(now))
        assertNull(RainRadar.latest("""{"host":"https://x","radar":{"past":[]}}"""))
        // A list that does not name a secure host is not used.
        assertNull(RainRadar.latest("""{"host":"http://x","radar":{"past":[{"time":5,"path":"/a"}]}}"""))
    }
}
