package com.paraglidingatlas.garud.data

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sinh
import kotlin.math.tan

/*
 * Terrain clearance (I3, beta): Terrarium elevation tiles (AWS open data, Mapzen terrain, no key), their
 * decoding, tile maths, bilinear lookup and the in-flight warning rule. Pure Kotlin; TerrainStore downloads
 * and caches the tiles. Beta: do not rely on it. Tiles are about 30 m per pixel at zoom 12, trees and
 * buildings are not in them, and heights are compared with GPS altitude.
 */

/** Web-mercator tile maths, as the slippy-map tiles use. */
object TerrainTiles {
    const val ZOOM = 12
    const val SIZE = 256

    /** The tile column (with fraction) for a longitude at zoom [z]. */
    fun x(lon: Double, z: Int = ZOOM): Double = (lon + 180.0) / 360.0 * (1 shl z)

    /** The tile row (with fraction) for a latitude at zoom [z]. */
    fun y(lat: Double, z: Int = ZOOM): Double {
        val r = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (1 shl z)
    }

    /** The latitude of the top edge of tile row [y] (fractional rows give points inside a tile). */
    fun lat(y: Double, z: Int = ZOOM): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * y / (1 shl z)))))

    fun lon(x: Double, z: Int = ZOOM): Double = x / (1 shl z) * 360.0 - 180.0

    /** The tiles (x, y) covering a box [radiusKm] around a point. */
    fun around(lat: Double, lon: Double, radiusKm: Double, z: Int = ZOOM): List<Pair<Int, Int>> {
        val dLat = radiusKm / 111.2
        val dLon = radiusKm / (111.2 * cos(Math.toRadians(lat)).coerceAtLeast(0.1))
        val x0 = floor(x(lon - dLon, z)).toInt(); val x1 = floor(x(lon + dLon, z)).toInt()
        val y0 = floor(y(lat + dLat, z)).toInt(); val y1 = floor(y(lat - dLat, z)).toInt()
        val n = 1 shl z
        return buildList { for (tx in x0..x1) for (ty in y0..y1) if (ty in 0 until n) add(((tx % n + n) % n) to ty) }
    }

    /** The radius to save terrain for: 20 km when that stays under [maxTiles] tiles, else [smallKm]. */
    fun saveRadiusKm(lat: Double, lon: Double, smallKm: Double = 10.0, wideKm: Double = 20.0, maxTiles: Int = 200): Double =
        if (around(lat, lon, wideKm).size <= maxTiles) wideKm else smallKm
}

/** One decoded tile: heights in metres, row by row from the top-left. */
class TerrainTile(val z: Int, val x: Int, val y: Int, val heights: FloatArray) {
    init { require(heights.size == TerrainTiles.SIZE * TerrainTiles.SIZE) }

    /**
     * Height at a point inside this tile given as pixel coordinates (0..256 across), bilinear between the
     * four nearest pixel centres; at the tile edge the nearest pixels are used.
     */
    fun at(px: Double, py: Double): Double {
        val n = TerrainTiles.SIZE
        val u = (px - 0.5).coerceIn(0.0, n - 1.0)
        val v = (py - 0.5).coerceIn(0.0, n - 1.0)
        val i0 = min(floor(u).toInt(), n - 2); val j0 = min(floor(v).toInt(), n - 2)
        val fu = u - i0; val fv = v - j0
        fun h(i: Int, j: Int) = heights[j * n + i].toDouble()
        val top = h(i0, j0) * (1 - fu) + h(i0 + 1, j0) * fu
        val bottom = h(i0, j0 + 1) * (1 - fu) + h(i0 + 1, j0 + 1) * fu
        return top * (1 - fv) + bottom * fv
    }
}

/** Something that knows the terrain height at a point, or null where it has no data. */
fun interface TerrainSource {
    fun heightAt(lat: Double, lon: Double): Double?
}

object Terrain {
    /**
     * The terrain along the line to the goal ([msl], metres above sea level) as height above the goal, the
     * way the goal horizon draws the glider (GPS height minus the goal's GPS height). The goal's GPS height is
     * turned into height above sea level with [goalGeoid] first (Android 14 and later). Without that, or for a
     * goal without a height, the ground at the goal is the base, so sea-level terrain is never measured against
     * an uncorrected GPS height. Null when there is no base.
     */
    fun aboveGoal(msl: List<Double?>, goalAlt: Double, goalGeoid: Double?): List<Double?>? {
        val base = (if (goalAlt.isFinite() && goalGeoid != null) goalAlt - goalGeoid else msl.lastOrNull()) ?: return null
        return msl.map { h -> h?.let { it - base } }
    }

    /** GPS altitude is good to about this many metres; it is taken off the height above ground. */
    const val GPS_MARGIN_M = 10.0

    /** Terrarium encoding: height = R x 256 + G + B / 256 - 32768 metres. */
    fun decode(r: Int, g: Int, b: Int): Double = r * 256.0 + g + b / 256.0 - 32768.0

    /** Heights for a whole tile from its ARGB pixels (as Android's Bitmap.getPixels gives them). */
    fun decodeTile(argb: IntArray): FloatArray = FloatArray(argb.size) { i ->
        val p = argb[i]
        decode((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF).toFloat()
    }

    /** Height at a point from the tiles [tile] can give (z, x, y to tile, or null when missing). */
    fun lookup(lat: Double, lon: Double, z: Int = TerrainTiles.ZOOM, tile: (Int, Int, Int) -> TerrainTile?): Double? {
        val fx = TerrainTiles.x(lon, z); val fy = TerrainTiles.y(lat, z)
        val tx = floor(fx).toInt(); val ty = floor(fy).toInt()
        val t = tile(z, tx, ty) ?: return null
        return t.at((fx - tx) * TerrainTiles.SIZE, (fy - ty) * TerrainTiles.SIZE)
    }

    /** Height above ground: GPS altitude minus terrain minus [GPS_MARGIN_M]. Null without terrain. */
    fun agl(altMsl: Double, groundM: Double?): Double? = groundM?.let { altMsl - it - GPS_MARGIN_M }

    /** The point [distM] metres from (lat, lon) along [bearingDeg] (flat approximation, fine for a few km). */
    fun along(lat: Double, lon: Double, bearingDeg: Double, distM: Double): DoubleArray {
        val b = Math.toRadians(bearingDeg)
        val dLat = distM * cos(b) / 111_195.0
        val dLon = distM * kotlin.math.sin(b) / (111_195.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        return doubleArrayOf(lat + dLat, lon + dLon)
    }

    /** Terrain heights at [n] evenly spaced points from (lat1, lon1) to (lat2, lon2), ends included; null where unknown. */
    fun profile(lat1: Double, lon1: Double, lat2: Double, lon2: Double, n: Int, src: TerrainSource): List<Double?> =
        (0 until n).map { i ->
            val f = if (n == 1) 0.0 else i / (n - 1.0)
            src.heightAt(lat1 + (lat2 - lat1) * f, lon1 + (lon2 - lon1) * f)
        }
}

/** One fix as the terrain warning needs it. */
data class TerrainFix(
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    /** GPS altitude above sea level, metres. */
    val altMsl: Double,
    /** Ground speed, m/s. */
    val speedMs: Double,
    /** Direction over the ground; null until the glider moves. */
    val trackDeg: Double?,
    /** Climb (negative in sink), m/s. */
    val vario: Double
)

/** What the terrain check found: height above ground (null without a tile) and whether to warn now. */
data class TerrainCheck(val aglM: Double?, val warn: Boolean, val minClearanceM: Double? = null)

/**
 * "Terrain close": the pilot is under [lowAglM] above ground and the terrain ahead, along the ground track
 * every [stepM] for the next [aheadS] seconds at the present ground speed, rises (higher than under the
 * pilot) to within [clearanceM] of the projected altitude. The projected altitude only ever goes down
 * (sink counts, climb does not), so a climb never hides a ridge. Quiet on the ground, for [launchQuietMs]
 * after take-off, under [quietAglM] above ground (the pilot is landing, a warning would only distract),
 * during a landing approach (the caller says when, see [landingApproach]), and after landing. At most one
 * warning every [repeatMs].
 */
class TerrainWarner(
    private val lowAglM: Double = 150.0,
    private val quietAglM: Double = 40.0,
    private val clearanceM: Double = 100.0,
    private val stepM: Double = 50.0,
    private val aheadS: Double = 30.0,
    private val launchQuietMs: Long = 120_000,
    private val repeatMs: Long = 30_000
) {
    private var lastWarnMs = Long.MIN_VALUE / 2

    fun reset() { lastWarnMs = Long.MIN_VALUE / 2 }

    companion object {
        const val APPROACH_DIST_M = 1_000.0
        const val APPROACH_AGL_M = 300.0

        /**
         * A landing approach, when "Terrain close" stays quiet: under [APPROACH_AGL_M] above ground and within
         * [APPROACH_DIST_M] of any of [spots] (the goal, saved places and the take-off point), each (lat, lon).
         */
        fun landingApproach(lat: Double, lon: Double, aglM: Double?, spots: List<DoubleArray>): Boolean =
            aglM != null && aglM < APPROACH_AGL_M && spots.any { Stats.haversine(lat, lon, it[0], it[1]) < APPROACH_DIST_M }
    }

    fun check(f: TerrainFix, takeoffMs: Long?, landed: Boolean, landingApproach: Boolean, src: TerrainSource): TerrainCheck {
        val ground = src.heightAt(f.lat, f.lon)
        val agl = Terrain.agl(f.altMsl, ground)
        if (ground == null || agl == null) return TerrainCheck(null, false)
        if (takeoffMs == null || landed || landingApproach || f.tMs - takeoffMs < launchQuietMs) return TerrainCheck(agl, false)
        if (agl >= lowAglM || agl < quietAglM) return TerrainCheck(agl, false)
        val track = f.trackDeg ?: return TerrainCheck(agl, false)
        val sink = min(f.vario, 0.0)
        val speed = f.speedMs.coerceAtLeast(0.0)
        val reach = speed * aheadS
        var minClear: Double? = null
        var d = stepM
        while (d <= reach + 1e-6) {
            val p = Terrain.along(f.lat, f.lon, track, d)
            val h = src.heightAt(p[0], p[1])
            if (h != null && h > ground + 10.0) {
                val t = d / speed
                val clear = f.altMsl + sink * t - h - Terrain.GPS_MARGIN_M
                if (minClear == null || clear < minClear) minClear = clear
            }
            d += stepM
        }
        val danger = minClear != null && minClear < clearanceM
        val warn = danger && f.tMs - lastWarnMs >= repeatMs
        if (warn) lastWarnMs = f.tMs
        return TerrainCheck(agl, warn, minClear)
    }
}
