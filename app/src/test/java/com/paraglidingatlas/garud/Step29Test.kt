package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.ReliefStyle
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Step 29: the new map's style document, the part that needs no phone. */
class Step29Test {
    private val path = listOf(doubleArrayOf(45.80, 6.20), doubleArrayOf(45.82, 6.23), doubleArrayOf(45.85, 6.25), doubleArrayOf(45.83, 6.28))

    @Test fun theColoursAreFittedToTheFlight() {
        val r = ReliefStyle.range(listOf(1250.0, 980.0, 2210.0, 463.0))
        assertEquals(400.0, r.lo, 0.01) // 50 m under the lowest point, on a round figure
        assertEquals(2250.0, r.hi, 0.01)
        val stops = ReliefStyle.stops(r)
        assertTrue("stops must rise", stops.zipWithNext().all { (a, b) -> a.first < b.first })
        assertTrue(stops.first().first < 400 && stops.last().first > 2250)
    }

    @Test fun aLowFlightStillGetsASpanOfColours() {
        val r = ReliefStyle.range(listOf(120.0, 90.0, 240.0))
        assertTrue(r.hi - r.lo >= 600)
        assertEquals(1500.0, ReliefStyle.range(emptyList()).hi, 0.01)
        assertEquals(1500.0, ReliefStyle.range(listOf(Double.NaN)).hi, 0.01)
    }

    @Test fun theTrackIsCutWhereItsColourChanges() {
        val red = 0xFFFF0000.toInt(); val blue = 0xFF0000FF.toInt()
        val (lines, points) = ReliefStyle.flight(path, listOf(blue, blue, red, red), listOf(doubleArrayOf(45.81, 6.21)))
        val f = lines.getJSONArray("features")
        assertEquals(2, f.length())
        assertEquals("#0000ff", f.getJSONObject(0).getJSONObject("properties").getString("c"))
        assertEquals("#ff0000", f.getJSONObject(1).getJSONObject("properties").getString("c"))
        // The red stretch starts where the blue one ends: no gap in the line.
        val a = f.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
        val b = f.getJSONObject(1).getJSONObject("geometry").getJSONArray("coordinates")
        assertEquals(a.getJSONArray(a.length() - 1).toString(), b.getJSONArray(0).toString())
        assertEquals(6.20, a.getJSONArray(0).getDouble(0), 1e-9) // longitude first, as map data wants it
        val kinds = (0 until points.getJSONArray("features").length()).map { points.getJSONArray("features").getJSONObject(it).getJSONObject("properties").getString("k") }
        assertEquals(listOf("to", "ld", "ph"), kinds)
    }

    @Test fun aTrackWithoutColoursIsOneLine() {
        val (lines, _) = ReliefStyle.flight(path, null, emptyList())
        assertEquals(1, lines.getJSONArray("features").length())
        assertEquals(0, ReliefStyle.flight(emptyList(), null, emptyList()).first.getJSONArray("features").length())
    }

    @Test fun theZoomShowsTheWholeTrack() {
        val b = ReliefStyle.bounds(path)
        assertTrue(b[0] < 45.80 && b[2] > 45.85 && b[1] < 6.20 && b[3] > 6.28)
        val z = ReliefStyle.zoom(b, 360.0, 300.0)
        // The width of the box at that zoom, in screen dots, must fit the map.
        val wide = (b[3] - b[1]) / 360.0 * 512 * Math.pow(2.0, z)
        assertTrue("width $wide", wide <= 360.5 && wide > 90)
        assertTrue(ReliefStyle.zoom(b, 360.0, 640.0) >= z)
    }

    @Test fun theStyleIsAWholeDocument() {
        val s = JSONObject(ReliefStyle.json(ReliefStyle.range(listOf(463.0, 2210.0)), path, null, emptyList()))
        assertEquals(8, s.getInt("version"))
        val layers = s.getJSONArray("layers")
        val ids = (0 until layers.length()).map { layers.getJSONObject(it).getString("id") }
        // Ground first, then shading, water, the flight, names, and the marks on top.
        assertTrue(ids.indexOf("tint") < ids.indexOf("shade") && ids.indexOf("shade") < ids.indexOf("water"))
        assertTrue(ids.indexOf("water") < ids.indexOf("track-line") && ids.indexOf("track-line") < ids.indexOf("marks"))
        for (i in 0 until layers.length()) layers.getJSONObject(i).optString("source").takeIf { it.isNotEmpty() }?.let { assertTrue(it, s.getJSONObject("sources").has(it)) }
        // Left in the build folder so the same document can be looked at in a browser; not part of the app.
        File("build").takeIf { it.isDirectory }?.let { dir ->
            val blue = 0xFF2B8FD6.toInt(); val red = 0xFFD92D20.toInt()
            val long = (0..60).map { doubleArrayOf(45.78 + it * 0.002 + 0.01 * Math.sin(it / 4.0), 6.20 + it * 0.0022) }
            File(dir, "relief-style.json").writeText(ReliefStyle.json(ReliefStyle.range(listOf(447.0, 2210.0)), long,
                long.indices.map { if (it in 25..38) red else blue }, listOf(long[20], long[44])))
        }
    }
}
