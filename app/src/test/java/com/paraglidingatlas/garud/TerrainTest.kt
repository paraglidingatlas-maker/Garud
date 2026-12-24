package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Terrain
import com.paraglidingatlas.garud.data.TerrainFix
import com.paraglidingatlas.garud.data.TerrainSource
import com.paraglidingatlas.garud.data.TerrainTile
import com.paraglidingatlas.garud.data.TerrainTiles
import com.paraglidingatlas.garud.data.TerrainWarner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class TerrainTest {
    // ---------- Terrarium decoding ----------

    /** The RGB a Terrarium tile uses for a height. */
    private fun encode(h: Double): Int {
        val v = h + 32768
        val r = floor(v / 256).toInt()
        val g = floor(v - r * 256).toInt()
        val b = ((v - floor(v)) * 256).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    @Test fun decodesTerrarium() {
        assertEquals(1234.5, Terrain.decode(132, 210, 128), 1e-9)
        assertEquals(-32768.0, Terrain.decode(0, 0, 0), 1e-9)
        assertEquals(0.0, Terrain.decode(128, 0, 0), 1e-9)
    }

    @Test fun decodesAGeneratedTileFromRawPixels() {
        val px = IntArray(256 * 256) { i -> encode((i % 256) * 2.0 + (i / 256) * 0.5) }
        val h = Terrain.decodeTile(px)
        assertEquals(0.0, h[0].toDouble(), 1e-3)
        assertEquals(20.0, h[10].toDouble(), 1e-3)
        assertEquals(510.0 + 127.5, h[255 * 256 + 255].toDouble(), 1e-2)
    }

    // ---------- bilinear lookup ----------

    /** Height = column number (east-west ramp), so lookups are easy to check. */
    private fun ramp() = TerrainTile(12, 0, 0, FloatArray(256 * 256) { i -> (i % 256).toFloat() })

    @Test fun bilinearBetweenPixelCentres() {
        val t = ramp()
        assertEquals(10.0, t.at(10.5, 3.5), 1e-9)
        assertEquals(10.5, t.at(11.0, 3.5), 1e-9)
        assertEquals(10.25, t.at(10.75, 100.0), 1e-9)
        // Edges clamp to the nearest pixels.
        assertEquals(0.0, t.at(0.0, 0.0), 1e-9)
        assertEquals(255.0, t.at(256.0, 256.0), 1e-9)
        // Rows: height = row number.
        val rows = TerrainTile(12, 0, 0, FloatArray(256 * 256) { i -> (i / 256).toFloat() })
        assertEquals(7.5, rows.at(50.0, 8.0), 1e-9)
    }

    // ---------- tile maths ----------

    @Test fun latLonToTileAndPixel() {
        assertEquals(2048.0, TerrainTiles.x(0.0), 1e-9)
        assertEquals(2048.0, TerrainTiles.y(0.0), 1e-9)
        assertEquals(0.0, TerrainTiles.x(-180.0), 1e-9)
        assertEquals(0.0, TerrainTiles.y(85.0511), 0.01)
        // Oslo (59.9 N, 10.75 E) is in zoom 12 tile 2170, 1191, at about pixel (80, 192).
        assertEquals(2170.311, TerrainTiles.x(10.75), 1e-3)
        assertEquals(1191.749, TerrainTiles.y(59.9), 1e-3)
        // Round trip.
        assertEquals(59.9, TerrainTiles.lat(TerrainTiles.y(59.9)), 1e-9)
        assertEquals(10.75, TerrainTiles.lon(TerrainTiles.x(10.75)), 1e-9)
    }

    @Test fun tilesAroundAndSaveRadius() {
        val near = TerrainTiles.around(59.9, 10.75, 3.0)
        assertTrue(near.size in 1..9)
        val x = floor(TerrainTiles.x(10.75)).toInt(); val y = floor(TerrainTiles.y(59.9)).toInt()
        assertTrue((x to y) in near)
        // 20 km stays under 200 tiles in Oslo and in Kenya, so terrain is saved wider than the map.
        assertEquals(20.0, TerrainTiles.saveRadiusKm(59.9, 10.75), 0.0)
        assertEquals(20.0, TerrainTiles.saveRadiusKm(0.67, 35.5), 0.0)
        assertEquals(10.0, TerrainTiles.saveRadiusKm(78.2, 15.6, maxTiles = 50), 0.0)
    }

    @Test fun lookupFindsTheRightTileAndPixel() {
        val lat = 59.9; val lon = 10.75
        val tx = floor(TerrainTiles.x(lon)).toInt(); val ty = floor(TerrainTiles.y(lat)).toInt()
        val t = ramp()
        val got = Terrain.lookup(lat, lon) { z, x, y -> if (z == 12 && x == tx && y == ty) t else null }!!
        val px = (TerrainTiles.x(lon) - tx) * 256
        assertEquals(px - 0.5, got, 1e-6)
        assertNull(Terrain.lookup(lat, lon + 1) { z, x, y -> if (x == tx && y == ty && z == 12) t else null })
    }

    @Test fun heightAboveGroundTakesTheGpsMargin() {
        assertEquals(290.0, Terrain.agl(800.0, 500.0)!!, 1e-9)
        assertNull(Terrain.agl(800.0, null))
    }

    // ---------- warning rule with a fake ridge ----------

    private val lat = 60.0
    private fun east(m: Double) = 10 + m / (111_195.0 * Math.cos(Math.toRadians(lat)))
    private fun x(lon: Double) = (lon - 10) * 111_195.0 * Math.cos(Math.toRadians(lat))

    /** Flat at 500 m to 1200 m east, a slope up to 900 m at 1500 m east, flat after. */
    private val ridge = TerrainSource { _, lon ->
        val m = x(lon)
        when { m < 1200 -> 500.0; m < 1500 -> 500 + (m - 1200) / 300 * 400; else -> 900.0 }
    }
    private val flat = TerrainSource { _, _ -> 500.0 }

    private fun fix(t: Long, xM: Double, alt: Double, track: Double? = 90.0, speed: Double = 10.0, vario: Double = -1.0) =
        TerrainFix(t, lat, east(xM), alt, speed, track, vario)

    private val takeoff = 0L
    private val airborne = 10 * 60_000L

    @Test fun warnsLowWithRisingGroundAhead() {
        val w = TerrainWarner()
        val c = w.check(fix(airborne, 1000.0, 640.0), takeoff, landed = false, landingApproach = false, src = ridge)
        assertEquals(130.0, c.aglM!!, 1e-6)
        assertTrue(c.warn)
        assertTrue(c.minClearanceM!! < 100)
    }

    @Test fun quietOverFlatGroundOrWhenHighEnough() {
        assertFalse(TerrainWarner().check(fix(airborne, 1000.0, 640.0), takeoff, false, false, flat).warn)
        val high = TerrainWarner().check(fix(airborne, 1000.0, 800.0), takeoff, false, false, ridge)
        assertEquals(290.0, high.aglM!!, 1e-6)
        assertFalse("not under 150 m above ground", high.warn)
    }

    @Test fun flyingAwayFromTheRidgeIsQuiet() {
        assertFalse(TerrainWarner().check(fix(airborne, 1000.0, 640.0, track = 270.0), takeoff, false, false, ridge).warn)
    }

    @Test fun climbDoesNotHideTheRidge() {
        // Climbing at 3 m/s would add 90 m in 30 s; only sink is projected, so it still warns.
        assertTrue(TerrainWarner().check(fix(airborne, 1000.0, 640.0, vario = 3.0), takeoff, false, false, ridge).warn)
    }

    @Test fun quietAtLaunchLandingAndOnTheGround() {
        val f = fix(60_000, 1000.0, 640.0)
        assertFalse("first 2 minutes after take-off", TerrainWarner().check(f, takeoff, false, false, ridge).warn)
        assertFalse("never took off", TerrainWarner().check(f, null, false, false, ridge).warn)
        assertFalse("landed", TerrainWarner().check(fix(airborne, 1000.0, 640.0), takeoff, true, false, ridge).warn)
        assertFalse("landing approach", TerrainWarner().check(fix(airborne, 1000.0, 640.0), takeoff, false, true, ridge).warn)
        assertFalse("no track yet", TerrainWarner().check(fix(airborne, 1000.0, 640.0, track = null), takeoff, false, false, ridge).warn)
    }

    @Test fun atMostEvery30s() {
        val w = TerrainWarner()
        assertTrue(w.check(fix(airborne, 1000.0, 640.0), takeoff, false, false, ridge).warn)
        assertFalse(w.check(fix(airborne + 10_000, 1000.0, 640.0), takeoff, false, false, ridge).warn)
        assertTrue(w.check(fix(airborne + 30_000, 1000.0, 640.0), takeoff, false, false, ridge).warn)
    }

    @Test fun noTileNoReading() {
        val c = TerrainWarner().check(fix(airborne, 1000.0, 640.0), takeoff, false, false) { _, _ -> null }
        assertNull(c.aglM)
        assertFalse(c.warn)
    }

    @Test fun quietUnder40mAboveGround() {
        // 535 m over 500 m ground: 25 m above ground after the GPS margin, rising ground ahead: landing, no warning.
        val c = TerrainWarner().check(fix(airborne, 1000.0, 535.0), takeoff, false, false, ridge)
        assertEquals(25.0, c.aglM!!, 1e-6)
        assertFalse(c.warn)
    }

    @Test fun landingApproachNearAnySavedPlaceOrTakeOff() {
        val spots = listOf(doubleArrayOf(lat, east(5_000.0)), doubleArrayOf(lat, east(0.0)))
        assertTrue("low, 800 m from a place", TerrainWarner.landingApproach(lat, east(4_200.0), 200.0, spots))
        assertTrue("low, near take-off", TerrainWarner.landingApproach(lat, east(500.0), 250.0, spots))
        assertFalse("high near a place", TerrainWarner.landingApproach(lat, east(4_200.0), 350.0, spots))
        assertFalse("low but far from every place", TerrainWarner.landingApproach(lat, east(2_500.0), 100.0, spots))
        assertFalse("no terrain", TerrainWarner.landingApproach(lat, east(4_200.0), null, spots))
        assertFalse("no places", TerrainWarner.landingApproach(lat, east(4_200.0), 100.0, emptyList()))
    }

    @Test fun goalProfileUsesTheSameSeaLevelBasis() {
        val msl = listOf(700.0, null, 640.0)
        // Goal GPS height 680 with a geoid of 40: 640 m above sea level, so the ground at the goal is level with it.
        assertEquals(listOf(60.0, null, 0.0), Terrain.aboveGoal(msl, 680.0, 40.0))
        // Without the geoid (Android before 14) the ground at the goal is the base, never the raw GPS height.
        assertEquals(listOf(60.0, null, 0.0), Terrain.aboveGoal(msl, 680.0, null))
        assertEquals(listOf(60.0, null, 0.0), Terrain.aboveGoal(msl, Double.NaN, 40.0))
        assertNull("no base", Terrain.aboveGoal(listOf(700.0, null), 680.0, null))
    }

    @Test fun profileToTheGoal() {
        val p = Terrain.profile(lat, east(0.0), lat, east(2000.0), 5, ridge)
        assertEquals(5, p.size)
        assertEquals(500.0, p[0]!!, 1e-6)
        assertEquals(900.0, p[4]!!, 1e-6)
    }
}
