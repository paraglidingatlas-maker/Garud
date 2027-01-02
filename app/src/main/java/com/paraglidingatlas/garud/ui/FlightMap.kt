package com.paraglidingatlas.garud.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.paraglidingatlas.garud.data.Place
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.TilesOverlay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Map tiles: OpenTopoMap through osmdroid, kept in the app's own storage. */
object Maps {
    /** OpenTopoMap asks for this credit to be clearly visible wherever its map is shown. */
    val CREDIT: String get() = tr("Map data © OpenStreetMap contributors, SRTM · Map style © OpenTopoMap (CC-BY-SA)")

    /** A small area only: OpenTopoMap welcomes app use as long as its server is not loaded by mass downloads. */
    const val AREA_RADIUS_KM = 10.0
    const val AREA_MIN_ZOOM = 8
    const val AREA_MAX_ZOOM = 14

    fun init(context: Context) {
        val base = File(context.filesDir, "osmdroid")
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = base
            osmdroidTileCache = File(base, "tiles")
            // Keep showing saved tiles for a month even when the phone has no signal to refresh them.
            expirationExtendedDuration = 30L * 24 * 3600 * 1000
            tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 250L * 1024 * 1024
        }
    }

    fun area(lat: Double, lon: Double, radiusKm: Double = AREA_RADIUS_KM): BoundingBox {
        val dLat = radiusKm / 111.2
        val dLon = radiusKm / (111.2 * cos(Math.toRadians(lat)).coerceAtLeast(0.1))
        return BoundingBox(lat + dLat, lon + dLon, lat - dLat, lon - dLon)
    }

    /** A map view used only to fetch tiles into the cache, never shown. */
    private fun headless(context: Context) = MapView(context).apply { setTileSource(TileSourceFactory.OpenTopo) }

    fun tilesInArea(context: Context, lat: Double, lon: Double): Int =
        CacheManager(headless(context)).possibleTilesInArea(area(lat, lon), AREA_MIN_ZOOM, AREA_MAX_ZOOM)

    /**
     * Step 7: a wider saved map. Beyond the detailed [AREA_RADIUS_KM], two rings with less detail, so a cross-country
     * flight has a map all the way: each (radius km, closest zoom). About 600 tiles in all, which keeps to
     * OpenTopoMap's request not to download in bulk.
     */
    val WIDE_RINGS = listOf(30.0 to 13, 60.0 to 11)
    const val WIDE_RADIUS_KM = 60

    /** Downloads the wide rings one after the other. [onProgress] gets (done, total) of the ring in work; [onDone] the tiles that failed. */
    fun saveWide(context: Context, lat: Double, lon: Double, onProgress: (Int, Int) -> Unit, onDone: (Int) -> Unit) {
        var failed = 0
        fun ring(i: Int) {
            if (i >= WIDE_RINGS.size) { onDone(failed); return }
            val (km, zoom) = WIDE_RINGS[i]
            saveBox(context, area(lat, lon, km), zoom, onProgress) { f -> failed += f; ring(i + 1) }
        }
        ring(0)
    }

    /** Downloads the tiles around a point. [onProgress] gets (done, total); [onDone] gets the number that failed. */
    fun saveArea(context: Context, lat: Double, lon: Double, onProgress: (Int, Int) -> Unit, onDone: (Int) -> Unit) =
        saveBox(context, area(lat, lon), AREA_MAX_ZOOM, onProgress, onDone)

    // Wave 4, I4-task: the same download for any box (a task's route), up to [maxZoom].
    fun tilesInBox(context: Context, box: BoundingBox, maxZoom: Int): Int =
        CacheManager(headless(context)).possibleTilesInArea(box, AREA_MIN_ZOOM, maxZoom)

    fun saveBox(context: Context, box: BoundingBox, maxZoom: Int, onProgress: (Int, Int) -> Unit, onDone: (Int) -> Unit) {
        val cm = CacheManager(headless(context))
        var total = 0
        cm.downloadAreaAsyncNoUI(context, box, AREA_MIN_ZOOM, maxZoom, object : CacheManager.CacheManagerCallback {
            override fun onTaskComplete() = onDone(0)
            override fun onTaskFailed(errors: Int) = onDone(errors)
            override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) = onProgress(progress, total)
            override fun downloadStarted() {}
            override fun setPossibleTilesInArea(n: Int) { total = n; onProgress(0, n) }
        })
    }
}

/** What the map draws on top of the tiles. */
class MapMarks(
    val path: List<DoubleArray> = emptyList(),
    val me: GeoPoint? = null,
    val trackDeg: Float? = null,
    val takeoff: GeoPoint? = null,
    val goal: Place? = null,
    val places: List<Place> = emptyList(),
    /** A colour (ARGB) for each point of [path], e.g. stress from pulse; null draws the track in orange. */
    val pathColors: List<Int>? = null,
    /**
     * For the replay: the track is drawn faint with the part up to and including this index of [path] bright,
     * and [pathColors] is not used. Drawn as two paths built from one projection of the track (redone only
     * when the track or the zoom changes), so a frame costs no work per point.
     */
    val flownTo: Int? = null,
    /** Airspace to outline (I2, beta); tap one for its name and limits. */
    val airspaces: List<com.paraglidingatlas.garud.data.Airspace> = emptyList(),
    /** Wave 4, I4-task: the task's cylinders and optimised line. */
    val task: TaskMarks? = null,
    /** G1, builder C: "Where you have flown" on the ground map only (never set by the in-flight map). */
    val flown: FlownMarks? = null,
    /** Step 4: the last thermals, already moved with the wind. */
    val thermals: List<ThermalMark> = emptyList(),
    /** Step 8: landing fields with their reach from where the pilot is. */
    val landings: List<LandingMark> = emptyList(),
    /** Step 9: the FAI triangle helper. */
    val fai: FaiMarks? = null,
    /** Step 10: where photos were taken (lat, lon), on the debrief map. */
    val photos: List<DoubleArray> = emptyList()
)

/**
 * Step 9: what the FAI helper draws. [sectors]: where a third turnpoint makes an FAI triangle of the longest stretch
 * flown ([leg]). [triangle]: a triangle flown but not closed, with the circle to fly into to close it ([closeM]) and
 * the smaller one that gives the closed factor ([bonusM]), both round [closeAt].
 */
class FaiMarks(
    val sectors: List<List<DoubleArray>> = emptyList(), val leg: List<DoubleArray> = emptyList(),
    val triangle: List<DoubleArray> = emptyList(), val closeAt: DoubleArray? = null, val closeM: Double = 0.0, val bonusM: Double = 0.0
)

/** Step 8: a landing field on the map. [reach] 2 height to spare, 1 tight, 0 out of reach or terrain in the way. */
class LandingMark(val lat: Double, val lon: Double, val name: String, val reach: Int, val label: String)

/** A thermal on the map: where to draw it, its climb as text, and how strongly (1 fresh, fading with age). */
class ThermalMark(val lat: Double, val lon: Double, val label: String, val strength: Float)

/** G1, builder C: the pilot's take-offs (lat, lon) and the stamped Atlas sites with their names. */
class FlownMarks(val takeoffs: List<DoubleArray>, val stamps: List<Pair<DoubleArray, String>>)

/** Wave 4, I4-task: a task drawn on the map. [line] is the optimised route, [goalLine] a goal line's two ends. */
class TaskMarks(val cylinders: List<TaskCircle>, val line: List<DoubleArray>, val goalLine: Pair<DoubleArray, DoubleArray>? = null,
    /** Step 27, the task map: a solid line from the glider ([aimFrom]) to the point to fly at on the next cylinder ([aim]). */
    val aimFrom: DoubleArray? = null, val aim: DoubleArray? = null)
class TaskCircle(val lat: Double, val lon: Double, val radiusM: Double, val tagged: Boolean = false, val next: Boolean = false)

private val Track = Color(0xFFFF6A1A)
private val Goal = Color(0xFF0E9F7E)
private val Me = Color(0xFF2B8FD6)
private val Ink = Color(0xFF14171C)
private val Flown = Color(0xFFFF6A1A)
private val Unflown = Color(0xFFFFC7A6)

/** Draws the track, take-off, places, goal and the glider on the osmdroid map. */
/** Step 11: the kk7 hotspot tiles as an osmdroid tile source (see data/Hotspots). */
private val HotspotSource = object : org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase(
    "kk7-thermals", 0, com.paraglidingatlas.garud.data.Hotspots.MAX_ZOOM, 256, ".png", arrayOf(com.paraglidingatlas.garud.data.Hotspots.BASE)) {
    override fun getTileURLString(i: Long): String = com.paraglidingatlas.garud.data.Hotspots.url(
        org.osmdroid.util.MapTileIndex.getZoom(i), org.osmdroid.util.MapTileIndex.getX(i), org.osmdroid.util.MapTileIndex.getY(i))
}

/** Step 7: one RainViewer radar picture as a tile source. Its name carries the picture's time, so tiles of an older picture are never shown for a newer one. */
private class RadarSource(val frame: com.paraglidingatlas.garud.data.RainRadar.Frame) : org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase(
    "rainviewer-" + frame.timeS, 0, com.paraglidingatlas.garud.data.RainRadar.MAX_ZOOM, 256, ".png", arrayOf(frame.base)) {
    override fun getTileURLString(i: Long): String = frame.url(
        org.osmdroid.util.MapTileIndex.getZoom(i), org.osmdroid.util.MapTileIndex.getX(i), org.osmdroid.util.MapTileIndex.getY(i))
}

private class MarksOverlay : Overlay() {
    var marks = MapMarks()
    /** Step 5: airspaces switched off for today, drawn dashed. */
    var airspaceOff: Set<String> = emptySet()
    /** Step 7: live wind stations, and the credits of the layers that are on (one line each, bottom left). */
    var stations: List<com.paraglidingatlas.garud.data.WindStation> = emptyList()
    var credits: List<String> = emptyList()
    private val arrow = android.graphics.Path()

    /**
     * Step 7: each station as an arrow flying with the wind, with "avg/gust" in the pilot's speed unit beside it:
     * green, amber from a 25 km/h gust, red from 35. A reading older than half an hour is grey. Names from zoom 12.
     */
    private fun drawStations(c: android.graphics.Canvas, mv: MapView, d: Float) {
        val z = mv.zoomLevelDouble
        if (z < 8.5) return
        val box = mv.boundingBox
        val pj = mv.projection
        val now = System.currentTimeMillis()
        val u = com.paraglidingatlas.garud.ui.Units(com.paraglidingatlas.garud.data.Settings.state.value)
        text.textSize = 12 * d; text.textAlign = Paint.Align.LEFT
        for (s in stations) {
            if (s.lat < box.latSouth || s.lat > box.latNorth || s.lon < box.lonWest || s.lon > box.lonEast) continue
            geo.setCoords(s.lat, s.lon); pj.toPixels(geo, pt)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            val stale = s.ageMin(now) > com.paraglidingatlas.garud.data.WindStations.STALE_MIN
            val col = if (stale) 0xFF8A8F98.toInt() else when (com.paraglidingatlas.garud.data.WindStations.level(s)) {
                2 -> 0xFFD92D20.toInt(); 1 -> 0xFFE08600.toInt(); else -> 0xFF0E9F7E.toInt()
            }
            // The arrow points where the wind goes: a reading of 270 (from the west) points east.
            c.save(); c.rotate((s.dirDeg + 180).toFloat(), x, y)
            arrow.rewind()
            arrow.moveTo(x, y - 13 * d); arrow.lineTo(x + 7 * d, y + 9 * d); arrow.lineTo(x, y + 4 * d); arrow.lineTo(x - 7 * d, y + 9 * d); arrow.close()
            line.pathEffect = null; line.color = android.graphics.Color.WHITE; line.strokeWidth = 3 * d; c.drawPath(arrow, line)
            fill.color = col; c.drawPath(arrow, fill)
            c.restore()
            val label = "" + u.speedOf(s.avgMs).roundToInt() + "/" + u.speedOf(s.maxMs).roundToInt() + if (z >= 12.0) "  " + s.name else ""
            val w = text.measureText(label)
            fill.color = android.graphics.Color.argb(215, 255, 255, 255)
            c.drawRoundRect(x + 12 * d, y - 9 * d, x + 20 * d + w, y + 8 * d, 5 * d, 5 * d, fill)
            text.color = if (stale) 0xFF5B616B.toInt() else Ink.toArgb()
            c.drawText(label, x + 16 * d, y + 4 * d, text)
        }
    }

    /** Step 15: aircraft reported by a carried FLARM or FANET device. */
    var traffic: List<com.paraglidingatlas.garud.data.TrafficItem> = emptyList()

    /**
     * Step 15: each aircraft as an arrow along its track (a dot when the track is unknown), dark, red while the device
     * raises an alarm for it, grey once not heard for ten seconds. Beside it the height above or below the pilot.
     */
    private fun drawTraffic(c: android.graphics.Canvas, mv: MapView, d: Float) {
        val box = mv.boundingBox
        val pj = mv.projection
        val now = System.currentTimeMillis()
        val u = com.paraglidingatlas.garud.ui.Units(com.paraglidingatlas.garud.data.Settings.state.value)
        text.textSize = 12 * d; text.textAlign = Paint.Align.LEFT
        for (t in traffic) {
            val la = t.lat ?: continue; val lo = t.lon ?: continue
            if (la < box.latSouth || la > box.latNorth || lo < box.lonWest || lo > box.lonEast) continue
            geo.setCoords(la, lo); pj.toPixels(geo, pt)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            val stale = t.ageMs(now) > com.paraglidingatlas.garud.data.Traffic.STALE_MS
            val col = when { stale -> 0xFF8A8F98.toInt(); t.target.alarm > 0 -> 0xFFD92D20.toInt(); else -> Ink.toArgb() }
            line.pathEffect = null; line.color = android.graphics.Color.WHITE; line.strokeWidth = 3 * d
            val track = t.target.trackDeg
            if (track != null) {
                c.save(); c.rotate(track + mv.mapOrientation, x, y)
                arrow.rewind()
                arrow.moveTo(x, y - 12 * d); arrow.lineTo(x + 8 * d, y + 9 * d); arrow.lineTo(x, y + 4 * d); arrow.lineTo(x - 8 * d, y + 9 * d); arrow.close()
                c.drawPath(arrow, line); fill.color = col; c.drawPath(arrow, fill)
                c.restore()
            } else {
                c.drawCircle(x, y, 7 * d, line); fill.color = col; c.drawCircle(x, y, 7 * d, fill)
            }
            val h = u.altOf(t.target.aboveM).roundToInt()
            val label = (if (h >= 0) "+" else "\u2212") + kotlin.math.abs(h)
            val w = text.measureText(label)
            fill.color = android.graphics.Color.argb(225, 255, 255, 255)
            c.drawRoundRect(x + 11 * d, y - 9 * d, x + 19 * d + w, y + 8 * d, 5 * d, 5 * d, fill)
            text.color = col
            c.drawText(label, x + 15 * d, y + 4 * d, text)
        }
    }

    /** Step 12: OpenStreetMap's take-offs and landings. */
    var osmSites: List<com.paraglidingatlas.garud.data.OsmSite> = emptyList()

    /** Step 12: a take-off as a small orange triangle, a landing as a green square, names from zoom 12. */
    private fun drawOsmSites(c: android.graphics.Canvas, mv: MapView, d: Float) {
        val z = mv.zoomLevelDouble
        if (z < 9.5) return
        val box = mv.boundingBox
        val pj = mv.projection
        text.textSize = 11 * d; text.textAlign = Paint.Align.LEFT
        line.pathEffect = null
        for (s in osmSites) {
            if (s.lat < box.latSouth || s.lat > box.latNorth || s.lon < box.lonWest || s.lon > box.lonEast) continue
            geo.setCoords(s.lat, s.lon); pj.toPixels(geo, pt)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            arrow.rewind()
            if (s.takeoff) { arrow.moveTo(x, y - 7 * d); arrow.lineTo(x + 6.5f * d, y + 5 * d); arrow.lineTo(x - 6.5f * d, y + 5 * d); arrow.close() }
            else arrow.addRect(x - 5 * d, y - 5 * d, x + 5 * d, y + 5 * d, android.graphics.Path.Direction.CW)
            line.color = android.graphics.Color.WHITE; line.strokeWidth = 3 * d; c.drawPath(arrow, line)
            fill.color = if (s.takeoff) Track.toArgb() else Goal.toArgb(); c.drawPath(arrow, fill)
            if (z >= 12.0) {
                val label = if (s.takeoff && s.facing.isNotEmpty()) s.name + " " + s.facing.joinToString("/") else s.name
                val w = text.measureText(label)
                fill.color = android.graphics.Color.argb(200, 255, 255, 255)
                c.drawRoundRect(x + 9 * d, y - 8 * d, x + 15 * d + w, y + 7 * d, 4 * d, 4 * d, fill)
                text.color = Ink.toArgb(); c.drawText(label, x + 12 * d, y + 3.5f * d, text)
            }
        }
    }

    /** Step 6: cables and power lines of the saved area. */
    var cables: List<com.paraglidingatlas.garud.data.Cable> = emptyList()
    private val cablePath = android.graphics.Path()
    private val cableDash = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)

    /**
     * Step 6: power lines in magenta, cableways in black dashes, each on a white edge so it reads on any map.
     * Only from a zoom where a line means something, the small ones only close in, and only those in view.
     */
    private fun drawCables(c: android.graphics.Canvas, mv: MapView, d: Float) {
        val z = mv.zoomLevelDouble
        if (z < 10.5) return
        val box = mv.boundingBox
        val pj = mv.projection
        for (pass in 0..1) for (cb in cables) {
            val small = cb.kind == com.paraglidingatlas.garud.data.CableKind.MINOR || cb.kind == com.paraglidingatlas.garud.data.CableKind.DRAG
            if (small && z < 13.0) continue
            if (cb.north < box.latSouth || cb.south > box.latNorth || cb.east < box.lonWest || cb.west > box.lonEast) continue
            cablePath.rewind()
            for (i in 0 until cb.size) {
                geo.setCoords(cb.lat(i), cb.lon(i)); pj.toPixels(geo, pt)
                if (i == 0) cablePath.moveTo(pt.x.toFloat(), pt.y.toFloat()) else cablePath.lineTo(pt.x.toFloat(), pt.y.toFloat())
            }
            val w = (if (small) 1.5f else 2.5f) * d
            if (pass == 0) { line.pathEffect = null; line.color = android.graphics.Color.argb(200, 255, 255, 255); line.strokeWidth = w + 2 * d }
            else {
                line.color = if (cb.kind.isPower) 0xFFC2185B.toInt() else 0xFF14171C.toInt()
                line.strokeWidth = w
                line.pathEffect = if (cb.kind.isPower) null else cableDash
            }
            c.drawPath(cablePath, line)
        }
        line.pathEffect = null
    }
    private val pt = android.graphics.Point()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val geo = GeoPoint(0.0, 0.0)

    // The replay's track (see [MapMarks.flownTo]): its points projected once, relative to the first point,
    // which is a pure shift for as long as the zoom stays the same.
    private var projectedFor: List<DoubleArray>? = null
    private var projectedZoom = Double.NaN
    private var projected = FloatArray(0)
    private val whole = android.graphics.Path()
    private val flown = android.graphics.Path()
    private var flownBuiltTo = -1

    private fun project(mv: MapView, path: List<DoubleArray>) {
        val pj = mv.projection
        if (projectedFor === path && projectedZoom == pj.zoomLevel) return
        if (projected.size != path.size * 2) projected = FloatArray(path.size * 2)
        geo.setCoords(path[0][0], path[0][1]); pj.toPixels(geo, pt)
        val ox = pt.x; val oy = pt.y
        whole.rewind()
        for (i in path.indices) {
            geo.setCoords(path[i][0], path[i][1]); pj.toPixels(geo, pt)
            val x = (pt.x - ox).toFloat(); val y = (pt.y - oy).toFloat()
            projected[2 * i] = x; projected[2 * i + 1] = y
            if (i == 0) whole.moveTo(x, y) else whole.lineTo(x, y)
        }
        projectedFor = path
        projectedZoom = pj.zoomLevel
        flownBuiltTo = -1
    }

    private fun drawReplayTrack(c: android.graphics.Canvas, mv: MapView, path: List<DoubleArray>, cut: Int, d: Float) {
        project(mv, path)
        val to = cut.coerceIn(0, path.lastIndex)
        if (flownBuiltTo != to) {
            flown.rewind()
            flown.moveTo(projected[0], projected[1])
            for (i in 1..to) flown.lineTo(projected[2 * i], projected[2 * i + 1])
            flownBuiltTo = to
        }
        geo.setCoords(path[0][0], path[0][1]); mv.projection.toPixels(geo, pt)
        c.save()
        c.translate(pt.x.toFloat(), pt.y.toFloat())
        line.color = android.graphics.Color.WHITE; line.strokeWidth = 7 * d; c.drawPath(whole, line)
        line.color = Unflown.toArgb(); line.strokeWidth = 4 * d; c.drawPath(whole, line)
        if (to > 0) { line.color = Flown.toArgb(); c.drawPath(flown, line) }
        c.restore()
    }

    override fun draw(c: android.graphics.Canvas, mv: MapView, shadow: Boolean) {
        if (shadow) return
        val pj = mv.projection
        val d = mv.resources.displayMetrics.density
        fun xy(lat: Double, lon: Double): android.graphics.Point { geo.setCoords(lat, lon); pj.toPixels(geo, pt); return pt }

        // Airspace outlines (beta), under everything else.
        if (marks.airspaces.isNotEmpty()) drawAirspaces(c, mv, marks.airspaces, d, airspaceOff)

        // Step 6: cables and power lines, over the airspace, under everything else.
        if (cables.isNotEmpty()) drawCables(c, mv, d)

        // Wave 4, I4-task: task cylinders and the optimised line.
        marks.task?.let { drawTask(c, mv, it, d) }

        // Step 9: the FAI helper, in violet, under the track.
        marks.fai?.let { f ->
            val violet = 0xFF7C3AED.toInt()
            fun outline(ps: List<DoubleArray>, close: Boolean): android.graphics.Path {
                val path = android.graphics.Path()
                ps.forEachIndexed { i, p -> val q = xy(p[0], p[1]); if (i == 0) path.moveTo(q.x.toFloat(), q.y.toFloat()) else path.lineTo(q.x.toFloat(), q.y.toFloat()) }
                if (close) path.close()
                return path
            }
            for (s in f.sectors) {
                val path = outline(s, true)
                fill.color = (violet and 0x00FFFFFF) or (0x22 shl 24); c.drawPath(path, fill)
                line.color = violet; line.strokeWidth = 2 * d; c.drawPath(path, line)
            }
            if (f.leg.size == 2) {
                line.color = violet; line.strokeWidth = 2 * d
                line.pathEffect = android.graphics.DashPathEffect(floatArrayOf(8 * d, 6 * d), 0f)
                c.drawPath(outline(f.leg, false), line); line.pathEffect = null
            }
            if (f.triangle.size == 3) {
                line.color = violet; line.strokeWidth = 3 * d; c.drawPath(outline(f.triangle, true), line)
            }
            f.closeAt?.let { at ->
                val q = xy(at[0], at[1]); val x = q.x.toFloat(); val y = q.y.toFloat()
                for ((i, r) in listOf(f.closeM, f.bonusM).withIndex()) {
                    if (r <= 0) continue
                    val e = com.paraglidingatlas.garud.data.TaskGeo.dest(at[0], at[1], 90.0, r)
                    val q2 = xy(e[0], e[1])
                    val px = kotlin.math.hypot((q2.x - x).toDouble(), (q2.y - y).toDouble()).toFloat()
                    fill.color = (violet and 0x00FFFFFF) or ((if (i == 0) 0x1A else 0x33) shl 24); c.drawCircle(x, y, px, fill)
                    line.color = violet; line.strokeWidth = (if (i == 0) 3f else 1.5f) * d; c.drawCircle(x, y, px, line)
                }
            }
        }

        // G1, builder C: where you have flown, under the places.
        marks.flown?.let { drawFlown(c, it, d, ::xy) }

        if (credits.isNotEmpty()) {
            // In screen coordinates: bottom left above the map's own credit, small, on a light plate so it reads on any map.
            pj.save(c, false, false)
            text.textSize = 10 * d; text.textAlign = Paint.Align.LEFT
            credits.forEachIndexed { i, label ->
                val w = text.measureText(label)
                val base = mv.height - (22 + 16 * i) * d
                fill.color = android.graphics.Color.argb(190, 255, 255, 255)
                c.drawRect(6 * d, base - 16 * d, 14 * d + w, base, fill)
                text.color = Ink.toArgb(); c.drawText(label, 10 * d, base - 4.5f * d, text)
            }
            pj.restore(c, false)
        }

        // Step 4: the last thermals, a ring with the climb in it, fainter with age.
        for (tm in marks.thermals) {
            val q = xy(tm.lat, tm.lon)
            val a = (tm.strength.coerceIn(0.2f, 1f) * 255).toInt()
            fill.color = android.graphics.Color.argb((a * 0.85f).toInt(), 14, 159, 126); c.drawCircle(q.x.toFloat(), q.y.toFloat(), 15 * d, fill)
            line.color = android.graphics.Color.argb(a, 255, 255, 255); line.strokeWidth = 2 * d; c.drawCircle(q.x.toFloat(), q.y.toFloat(), 15 * d, line)
            text.textSize = 12 * d; text.color = android.graphics.Color.argb(a, 255, 255, 255); text.textAlign = Paint.Align.CENTER
            c.drawText(tm.label, q.x.toFloat(), q.y + 4.5f * d, text)
            text.textAlign = Paint.Align.LEFT
        }

        // Places as small dots with their names.
        text.textSize = 13 * d
        for (p in marks.places) {
            if (p == marks.goal) continue
            val q = xy(p.lat, p.lon)
            fill.color = android.graphics.Color.WHITE; c.drawCircle(q.x.toFloat(), q.y.toFloat(), 7 * d, fill)
            fill.color = Ink.toArgb(); c.drawCircle(q.x.toFloat(), q.y.toFloat(), 4.5f * d, fill)
            text.color = Ink.toArgb(); c.drawText(p.name, q.x + 10 * d, q.y + 4 * d, text)
        }

        // Step 8: landing fields. In reach: a coloured disc with an "L" and the height to spare; out of reach: a grey ring.
        for (f in marks.landings) {
            val q = xy(f.lat, f.lon)
            val x = q.x.toFloat(); val y = q.y.toFloat()
            if (f.reach == 0) {
                fill.color = 0xCCFFFFFF.toInt(); c.drawCircle(x, y, 7 * d, fill)
                line.color = 0xFF6B7280.toInt(); line.strokeWidth = 2 * d; c.drawCircle(x, y, 7 * d, line)
                continue
            }
            val col = if (f.reach == 2) 0xFF0E9F7E.toInt() else 0xFFE08A00.toInt()
            fill.color = android.graphics.Color.WHITE; c.drawCircle(x, y, 12 * d, fill)
            fill.color = col; c.drawCircle(x, y, 10 * d, fill)
            text.textSize = 13 * d; text.color = android.graphics.Color.WHITE
            text.textAlign = Paint.Align.CENTER; c.drawText("L", x, y + 4.5f * d, text); text.textAlign = Paint.Align.LEFT
            if (f.label.isNotEmpty()) {
                // The height to spare, under the disc (a saved place has its name to the right already).
                val w = text.measureText(f.label)
                fill.color = 0xE6FFFFFF.toInt()
                c.drawRoundRect(x - w / 2 - 4 * d, y + 13 * d, x + w / 2 + 4 * d, y + 30 * d, 6 * d, 6 * d, fill)
                text.color = col; text.textAlign = Paint.Align.CENTER
                c.drawText(f.label, x, y + 26 * d, text); text.textAlign = Paint.Align.LEFT
            }
        }

        // Step 12: OpenStreetMap's take-offs and landings.
        if (osmSites.isNotEmpty()) drawOsmSites(c, mv, d)

        // Step 7: live wind stations, under the track.
        if (stations.isNotEmpty()) drawStations(c, mv, d)

        // The track flown so far.
        val cut = marks.flownTo
        if (cut != null && marks.path.size >= 2) drawReplayTrack(c, mv, marks.path, cut, d)
        else if (marks.path.size >= 2) {
            val path = android.graphics.Path()
            marks.path.forEachIndexed { i, p ->
                val q = xy(p[0], p[1])
                if (i == 0) path.moveTo(q.x.toFloat(), q.y.toFloat()) else path.lineTo(q.x.toFloat(), q.y.toFloat())
            }
            line.color = android.graphics.Color.WHITE; line.strokeWidth = 7 * d; c.drawPath(path, line)
            val cols = marks.pathColors
            if (cols != null && cols.size == marks.path.size) {
                line.strokeWidth = 4 * d
                var ax = xy(marks.path[0][0], marks.path[0][1]).x.toFloat()
                var ay = pt.y.toFloat()
                for (i in 1 until marks.path.size) {
                    val q = xy(marks.path[i][0], marks.path[i][1])
                    line.color = cols[i]; c.drawLine(ax, ay, q.x.toFloat(), q.y.toFloat(), line)
                    ax = q.x.toFloat(); ay = q.y.toFloat()
                }
            } else {
                line.color = Track.toArgb(); line.strokeWidth = 4 * d; c.drawPath(path, line)
            }
        }

        // Step 10: photos, as white discs with a dark lens, over the track.
        for (p in marks.photos) {
            val q = xy(p[0], p[1]); val x = q.x.toFloat(); val y = q.y.toFloat()
            fill.color = Ink.toArgb(); c.drawCircle(x, y, 9 * d, fill)
            fill.color = android.graphics.Color.WHITE; c.drawCircle(x, y, 7.5f * d, fill)
            fill.color = Ink.toArgb(); c.drawCircle(x, y, 3.5f * d, fill)
        }

        // Dashed line from the glider to the goal.
        val me = marks.me
        val goal = marks.goal
        if (me != null && goal != null) {
            val a = xy(me.latitude, me.longitude); val ax = a.x.toFloat(); val ay = a.y.toFloat()
            val b = xy(goal.lat, goal.lon)
            line.color = Goal.toArgb(); line.strokeWidth = 3 * d
            line.pathEffect = android.graphics.DashPathEffect(floatArrayOf(12 * d, 8 * d), 0f)
            c.drawLine(ax, ay, b.x.toFloat(), b.y.toFloat(), line)
            line.pathEffect = null
        }

        // Take-off: a triangle.
        marks.takeoff?.let { t ->
            val q = xy(t.latitude, t.longitude); val x = q.x.toFloat(); val y = q.y.toFloat()
            val tri = android.graphics.Path().apply { moveTo(x, y - 11 * d); lineTo(x + 10 * d, y + 7 * d); lineTo(x - 10 * d, y + 7 * d); close() }
            fill.color = android.graphics.Color.WHITE; c.drawPath(tri, fill)
            line.color = Ink.toArgb(); line.strokeWidth = 2.5f * d; c.drawPath(tri, line)
        }

        // Goal: a flag.
        goal?.let { g ->
            val q = xy(g.lat, g.lon); val x = q.x.toFloat(); val y = q.y.toFloat()
            line.color = Ink.toArgb(); line.strokeWidth = 3 * d; c.drawLine(x, y, x, y - 30 * d, line)
            val flag = android.graphics.Path().apply { moveTo(x, y - 30 * d); lineTo(x + 20 * d, y - 23 * d); lineTo(x, y - 16 * d); close() }
            fill.color = Goal.toArgb(); c.drawPath(flag, fill)
            fill.color = Ink.toArgb(); c.drawCircle(x, y, 4 * d, fill)
            text.color = Ink.toArgb(); text.textSize = 14 * d; c.drawText(g.name, x + 24 * d, y - 18 * d, text)
        }

        // Step 15: other aircraft, over everything but the glider itself.
        if (traffic.isNotEmpty()) drawTraffic(c, mv, d)

        // The glider: a blue dot with its direction of travel.
        me?.let { m ->
            val q = xy(m.latitude, m.longitude); val x = q.x.toFloat(); val y = q.y.toFloat()
            marks.trackDeg?.let { tr ->
                c.save(); c.rotate(tr + mv.mapOrientation, x, y)
                val arrow = android.graphics.Path().apply { moveTo(x, y - 24 * d); lineTo(x + 9 * d, y - 6 * d); lineTo(x - 9 * d, y - 6 * d); close() }
                fill.color = Me.toArgb(); c.drawPath(arrow, fill)
                c.restore()
            }
            fill.color = android.graphics.Color.WHITE; c.drawCircle(x, y, 11 * d, fill)
            fill.color = Me.toArgb(); c.drawCircle(x, y, 8 * d, fill)
        }
    }
}

// G1, builder C: take-offs as small sky-blue dots, stamped Atlas sites as a ring with the name. Never red.
// G1 review: the ring is the Journeys colour for a light map, not the "New" green.
private val flownFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
private val flownRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
private val flownText = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
private val FlownDot = Color(0xFF2B8FD6)
private val Stamped = JOURNEYS_ON_LIGHT

private fun drawFlown(c: android.graphics.Canvas, f: FlownMarks, d: Float, xy: (Double, Double) -> android.graphics.Point) {
    for (p in f.takeoffs) {
        val q = xy(p[0], p[1])
        flownFill.color = android.graphics.Color.WHITE; c.drawCircle(q.x.toFloat(), q.y.toFloat(), 5.5f * d, flownFill)
        flownFill.color = FlownDot.toArgb(); c.drawCircle(q.x.toFloat(), q.y.toFloat(), 3.5f * d, flownFill)
    }
    flownText.textSize = 13 * d
    for ((p, name) in f.stamps) {
        val q = xy(p[0], p[1]); val x = q.x.toFloat(); val y = q.y.toFloat()
        flownRing.color = android.graphics.Color.WHITE; flownRing.strokeWidth = 7 * d; c.drawCircle(x, y, 11 * d, flownRing)
        flownRing.color = Stamped.toArgb(); flownRing.strokeWidth = 3.5f * d; c.drawCircle(x, y, 11 * d, flownRing)
        flownText.color = android.graphics.Color.WHITE; flownText.style = Paint.Style.STROKE; flownText.strokeWidth = 3 * d
        c.drawText(name, x + 16 * d, y + 5 * d, flownText)
        flownText.color = Ink.toArgb(); flownText.style = Paint.Style.FILL
        c.drawText(name, x + 16 * d, y + 5 * d, flownText)
    }
}

// Wave 4, I4-task: cylinders as circles (green once reached, orange for the next), the route as a dashed line.
// Drawing happens on the main thread only, so one set of paints and scratch objects serves every map.
private val taskStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
private val taskFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
private val taskPt = android.graphics.Point()
private val taskGeo = GeoPoint(0.0, 0.0)
private val taskPath = android.graphics.Path()
private var taskDash: android.graphics.DashPathEffect? = null
private var taskDashD = 0f

private fun drawTask(c: android.graphics.Canvas, mv: MapView, t: TaskMarks, d: Float) {
    val pj = mv.projection
    val pt = taskPt
    val geo = taskGeo
    val stroke = taskStroke.apply { strokeWidth = 3 * d; pathEffect = null }
    val fill = taskFill
    for (cy in t.cylinders) {
        geo.setCoords(cy.lat, cy.lon); pj.toPixels(geo, pt)
        val x = pt.x.toFloat(); val y = pt.y.toFloat()
        val e = com.paraglidingatlas.garud.data.TaskGeo.dest(cy.lat, cy.lon, 90.0, cy.radiusM)
        geo.setCoords(e[0], e[1]); pj.toPixels(geo, pt)
        val r = kotlin.math.hypot((pt.x - x).toDouble(), (pt.y - y).toDouble()).toFloat().coerceAtLeast(3 * d)
        val col = when { cy.tagged -> Goal; cy.next -> Track; else -> Me }
        fill.color = col.copy(alpha = 0.12f).toArgb(); c.drawCircle(x, y, r, fill)
        stroke.color = col.toArgb(); c.drawCircle(x, y, r, stroke)
    }
    t.goalLine?.let { (a, b) ->
        geo.setCoords(a[0], a[1]); pj.toPixels(geo, pt); val ax = pt.x.toFloat(); val ay = pt.y.toFloat()
        geo.setCoords(b[0], b[1]); pj.toPixels(geo, pt)
        stroke.color = Ink.toArgb(); stroke.strokeWidth = 5 * d; c.drawLine(ax, ay, pt.x.toFloat(), pt.y.toFloat(), stroke)
    }
    if (t.line.size >= 2) {
        val path = taskPath.apply { reset() }
        t.line.forEachIndexed { i, p ->
            geo.setCoords(p[0], p[1]); pj.toPixels(geo, pt)
            if (i == 0) path.moveTo(pt.x.toFloat(), pt.y.toFloat()) else path.lineTo(pt.x.toFloat(), pt.y.toFloat())
        }
        stroke.color = Ink.toArgb(); stroke.strokeWidth = 2.5f * d
        if (taskDash == null || taskDashD != d) { taskDash = android.graphics.DashPathEffect(floatArrayOf(10 * d, 7 * d), 0f); taskDashD = d }
        stroke.pathEffect = taskDash
        c.drawPath(path, stroke)
        stroke.pathEffect = null
    }
    // Step 27: the line to fly, white under orange so it reads on any ground, and a ring on the point to aim for.
    if (t.aimFrom != null && t.aim != null) {
        geo.setCoords(t.aimFrom[0], t.aimFrom[1]); pj.toPixels(geo, pt); val ax = pt.x.toFloat(); val ay = pt.y.toFloat()
        geo.setCoords(t.aim[0], t.aim[1]); pj.toPixels(geo, pt); val bx = pt.x.toFloat(); val by = pt.y.toFloat()
        stroke.color = android.graphics.Color.WHITE; stroke.strokeWidth = 9 * d; stroke.strokeCap = Paint.Cap.ROUND
        c.drawLine(ax, ay, bx, by, stroke)
        stroke.color = Track.toArgb(); stroke.strokeWidth = 5 * d
        c.drawLine(ax, ay, bx, by, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        fill.color = android.graphics.Color.WHITE; c.drawCircle(bx, by, 9 * d, fill)
        stroke.strokeWidth = 4 * d; c.drawCircle(bx, by, 9 * d, stroke)
        fill.color = Track.toArgb(); c.drawCircle(bx, by, 3.5f * d, fill)
    }
}

/**
 * The map: OpenTopoMap tiles with the flight drawn on top. With [follow] the map keeps the glider in the
 * middle; a drag by the pilot calls [onDrag] so the caller can stop following. [onLongPress] adds a place.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FlightMap(
    marks: MapMarks,
    modifier: Modifier = Modifier,
    follow: Boolean = true,
    zoom: Double = 13.0,
    centre: GeoPoint? = null,
    recentre: Int = 0,
    onDrag: () -> Unit = {},
    onLongPress: ((Double, Double) -> Unit)? = null,
    /**
     * Step 27, the task map: the ground to keep on screen while following (north, south, east, west), from
     * [com.paraglidingatlas.garud.data.RaceMap.frame]. The map then sets its own zoom; [zoomBias] is the pilot's steps
     * in or out.
     */
    fit: DoubleArray? = null,
    zoomBias: Int = 0
) {
    if (LocalInspectionMode.current) { MapPreview(marks, modifier); return }
    val fitZoom = remember { arrayOfNulls<Double>(1) }
    val overlay = remember { MarksOverlay() }
    // The airspace tapped last (I2): its name and limits are shown over the map until tapped away.
    var tapped by remember { mutableStateOf<List<com.paraglidingatlas.garud.data.Airspace>>(emptyList()) }
    val marksNow = rememberUpdatedState(marks)
    val holder = remember { arrayOfNulls<MapView>(1) }
    val hotLayer = remember { arrayOfNulls<TilesOverlay>(1) } // Step 11
    val mapPrefs = com.paraglidingatlas.garud.data.Settings.state.collectAsStateWithLifecycle().value
    val hotspots = mapPrefs.hotspots
    val airOff = remember(mapPrefs.airspaceOff) {
        com.paraglidingatlas.garud.data.AirspaceOff.ids(mapPrefs.airspaceOff, com.paraglidingatlas.garud.data.AirspaceOff.day(System.currentTimeMillis()))
    }
    // Step 6: the cables this recording checks against, else the ones last loaded for a map.
    val flightCables by com.paraglidingatlas.garud.record.SafetyFeed.cables.collectAsStateWithLifecycle()
    val savedCables by com.paraglidingatlas.garud.data.CableStore.near.collectAsStateWithLifecycle()
    val cables = if (mapPrefs.cables) (flightCables ?: savedCables)?.items.orEmpty() else emptyList()
    // Step 7: wind stations and the rain radar. Both need signal, so neither is asked for in low-power mode while
    // recording. Asked about once a minute while a map is open; the stores decide when a new download is due.
    val radarLayer = remember { arrayOfNulls<TilesOverlay>(1) }
    val radarFor = remember { longArrayOf(0L) }
    val windNear by com.paraglidingatlas.garud.data.WindStationStore.near.collectAsStateWithLifecycle()
    val radarFrame by com.paraglidingatlas.garud.data.RainRadar.frame.collectAsStateWithLifecycle()
    val stations = remember(windNear, mapPrefs.windStations) {
        if (mapPrefs.windStations) com.paraglidingatlas.garud.data.WindStations.shown(windNear?.items.orEmpty(), System.currentTimeMillis()) else emptyList()
    }
    val mapContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.LaunchedEffect(mapPrefs.windStations, mapPrefs.rainRadar) {
        if (!mapPrefs.windStations && !mapPrefs.rainRadar) return@LaunchedEffect
        while (true) {
            val p = com.paraglidingatlas.garud.data.Settings.state.value
            val online = !(p.lowPower && com.paraglidingatlas.garud.record.FlightRecorder.state.value.recording)
            val at = holder[0]?.mapCenter
            if (online && at != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (p.windStations) com.paraglidingatlas.garud.data.WindStationStore.refresh(mapContext, at.latitude, at.longitude)
                if (p.rainRadar) com.paraglidingatlas.garud.data.RainRadar.refresh(mapContext)
            }
            kotlinx.coroutines.delay(if (at == null) 1_000 else 60_000)
        }
    }
    // Step 12: OpenStreetMap's sites from the saved area.
    val osmNear by com.paraglidingatlas.garud.data.OsmSiteStore.near.collectAsStateWithLifecycle()
    val osmSites = if (mapPrefs.osmSites) osmNear?.items.orEmpty() else emptyList()
    // Step 15: aircraft from a carried FLARM or FANET device. The list is aged once a second while a map is open.
    val trafficNow by com.paraglidingatlas.garud.record.TrafficFeed.now.collectAsStateWithLifecycle()
    val traffic = if (mapPrefs.traffic) trafficNow.items else emptyList()
    androidx.compose.runtime.LaunchedEffect(trafficNow.linked) {
        while (trafficNow.linked) { kotlinx.coroutines.delay(1_000); com.paraglidingatlas.garud.record.TrafficFeed.tick() }
    }
    val lastRecentre = remember { intArrayOf(-1) }
    DisposableEffect(Unit) { onDispose { hotLayer[0]?.onDetach(holder[0]); radarLayer[0]?.onDetach(holder[0]); holder[0]?.onDetach() } }
    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.OpenTopo)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    controller.setZoom(zoom)
                    (centre ?: marks.me ?: marks.goal?.let { GeoPoint(it.lat, it.lon) }
                        ?: marks.task?.cylinders?.firstOrNull()?.let { GeoPoint(it.lat, it.lon) })?.let { controller.setCenter(it) }
                    overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            p ?: return false
                            tapped = airspacesAt(marksNow.value.airspaces, p.latitude, p.longitude)
                            return tapped.isNotEmpty()
                        }
                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (onLongPress == null) return false
                            p?.let { onLongPress(it.latitude, it.longitude) }; return true
                        }
                    }))
                    overlays.add(overlay)
                    setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_MOVE) onDrag(); false }
                    onResume()
                    holder[0] = this
                }
            },
            update = { mv ->
                // Wave 6, 6.5: in low-power mode the map uses only tiles already on the phone while recording.
                mv.setUseDataConnection(!(com.paraglidingatlas.garud.data.Settings.state.value.lowPower &&
                    com.paraglidingatlas.garud.record.FlightRecorder.state.value.recording))
                // Step 11: the hotspot layer goes under the marks, over the map.
                val online = !(com.paraglidingatlas.garud.data.Settings.state.value.lowPower && com.paraglidingatlas.garud.record.FlightRecorder.state.value.recording)
                if (hotspots && hotLayer[0] == null) try {
                    val provider = org.osmdroid.tileprovider.MapTileProviderBasic(mv.context.applicationContext, HotspotSource)
                    // The map draws again when one of these tiles arrives.
                    provider.tileRequestCompleteHandlers.add(mv.tileRequestCompleteHandler)
                    hotLayer[0] = TilesOverlay(provider, mv.context).apply {
                        loadingBackgroundColor = android.graphics.Color.TRANSPARENT
                        loadingLineColor = android.graphics.Color.TRANSPARENT
                    }
                    mv.overlays.add(0, hotLayer[0])
                } catch (_: Exception) { hotLayer[0] = null }
                if (!hotspots && hotLayer[0] != null) { mv.overlays.remove(hotLayer[0]); hotLayer[0]?.onDetach(mv); hotLayer[0] = null }
                hotLayer[0]?.setUseDataConnection(online)
                // Step 7: the rain radar, over the hotspots, under the marks. A newer picture replaces the layer.
                val frame = if (mapPrefs.rainRadar) radarFrame else null
                if (radarLayer[0] != null && (frame == null || frame.timeS != radarFor[0])) {
                    mv.overlays.remove(radarLayer[0]); radarLayer[0]?.onDetach(mv); radarLayer[0] = null
                }
                if (frame != null && radarLayer[0] == null) try {
                    val provider = org.osmdroid.tileprovider.MapTileProviderBasic(mv.context.applicationContext, RadarSource(frame))
                    provider.tileRequestCompleteHandlers.add(mv.tileRequestCompleteHandler)
                    radarLayer[0] = TilesOverlay(provider, mv.context).apply {
                        loadingBackgroundColor = android.graphics.Color.TRANSPARENT
                        loadingLineColor = android.graphics.Color.TRANSPARENT
                        setColorFilter(android.graphics.PorterDuffColorFilter(android.graphics.Color.argb(170, 255, 255, 255), android.graphics.PorterDuff.Mode.DST_IN))
                    }
                    radarFor[0] = frame.timeS
                    mv.overlays.add(if (hotLayer[0] != null) 1 else 0, radarLayer[0])
                } catch (_: Exception) { radarLayer[0] = null }
                radarLayer[0]?.setUseDataConnection(online)
                overlay.stations = stations
                overlay.credits = buildList {
                    if (hotLayer[0] != null) add(com.paraglidingatlas.garud.data.Hotspots.CREDIT)
                    if (stations.isNotEmpty()) add(com.paraglidingatlas.garud.data.WindStations.CREDIT)
                    if (radarLayer[0] != null && frame != null) add(com.paraglidingatlas.garud.data.RainRadar.CREDIT + " · " +
                        java.text.SimpleDateFormat("HH:mm", java.util.Locale.UK).format(java.util.Date(frame.timeS * 1000)))
                }
                overlay.marks = marks
                overlay.airspaceOff = airOff
                overlay.cables = cables
                overlay.osmSites = osmSites
                overlay.traffic = traffic
                if (lastRecentre[0] != recentre) {
                    lastRecentre[0] = recentre
                    (marks.me ?: centre)?.let { mv.controller.animateTo(it) }
                } else if (follow && fit != null && mv.width > 0 && mv.height > 0) try {
                    // Step 27: zoom so the glider and the point to aim for are both on screen.
                    val rm = com.paraglidingatlas.garud.data.RaceMap
                    val box = org.osmdroid.util.BoundingBox(fit[0], fit[2], fit[1], fit[3])
                    val fits = MapView.getTileSystem().getBoundingBoxZoom(box, mv.width, mv.height)
                    val z = rm.zoom(fits, fitZoom[0], zoomBias)
                    fitZoom[0] = z
                    if (kotlin.math.abs(mv.zoomLevelDouble - z) > 0.01) mv.controller.setZoom(z)
                    val at = if (rm.showsFrame(fits, z)) rm.centre(fit).let { GeoPoint(it[0], it[1]) } else marks.me
                    at?.let { mv.controller.setCenter(it) }
                } catch (_: Exception) { marks.me?.let { mv.controller.setCenter(it) } }
                else if (follow) marks.me?.let { mv.controller.setCenter(it) }
                mv.invalidate()
            },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            Maps.CREDIT, color = Ink, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp)
        )
        if (marks.airspaces.isNotEmpty()) AirspaceLegend(tapped, { tapped = emptyList() }, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 22.dp))
    }
}

/** Stand-in for the map in screenshots taken without a phone: the same marks on a plain ground. */
@Composable
private fun MapPreview(marks: MapMarks, modifier: Modifier) {
    Box(modifier.background(Color(0xFFE9E4D6))) {
        Canvas(Modifier.fillMaxSize()) {
            val pts = buildList {
                marks.path.forEach { add(it[0] to it[1]) }
                marks.me?.let { add(it.latitude to it.longitude) }
                marks.takeoff?.let { add(it.latitude to it.longitude) }
                marks.goal?.let { add(it.lat to it.lon) }
                marks.task?.cylinders?.forEach { add(it.lat to it.lon) } // Wave 4, I4-task
            }
            if (pts.isEmpty()) return@Canvas
            val la0 = pts.minOf { it.first }; val la1 = pts.maxOf { it.first }
            val lo0 = pts.minOf { it.second }; val lo1 = pts.maxOf { it.second }
            val span = maxOf(la1 - la0, (lo1 - lo0), 1e-4) * 1.25
            val cla = (la0 + la1) / 2; val clo = (lo0 + lo1) / 2
            val s = minOf(size.width, size.height) / span.toFloat()
            fun o(lat: Double, lon: Double) = Offset(size.width / 2 + ((lon - clo) * s).toFloat(), size.height / 2 - ((lat - cla) * s).toFloat())
            // Contour-like rings, so it reads as a map.
            for (k in 1..6) drawCircle(Color(0xFFD6CDB6), size.minDimension * k / 7f, Offset(size.width * 0.3f, size.height * 0.7f), style = Stroke(1.dp.toPx()))
            // Wave 4, I4-task: cylinders and the optimised line (radius to scale in latitude).
            marks.task?.let { t ->
                for (cy in t.cylinders) {
                    val col = when { cy.tagged -> Goal; cy.next -> Track; else -> Me }
                    val rp = (cy.radiusM / 111_195.0 * s).toFloat().coerceAtLeast(3.dp.toPx())
                    drawCircle(col.copy(alpha = 0.12f), rp, o(cy.lat, cy.lon))
                    drawCircle(col, rp, o(cy.lat, cy.lon), style = Stroke(2.5.dp.toPx()))
                }
                for (i in 1 until t.line.size) drawLine(Ink, o(t.line[i - 1][0], t.line[i - 1][1]), o(t.line[i][0], t.line[i][1]), 2.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
            }
            for (a in marks.airspaces) {
                if (a.type in com.paraglidingatlas.garud.data.AirspaceTypes.NOT_DRAWN) continue
                val p = Path()
                a.polygon.forEachIndexed { i, q -> val v = o(q[0], q[1]); if (i == 0) p.moveTo(v.x, v.y) else p.lineTo(v.x, v.y) }
                p.close()
                val col = Color(airspaceColour(a.type))
                drawPath(p, col.copy(alpha = 0.10f))
                drawPath(p, col, style = Stroke(2.5.dp.toPx()))
            }
            if (marks.path.size >= 2) {
                val p = Path()
                marks.path.forEachIndexed { i, q -> val v = o(q[0], q[1]); if (i == 0) p.moveTo(v.x, v.y) else p.lineTo(v.x, v.y) }
                drawPath(p, Color.White, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val cols = marks.pathColors
                val cut = marks.flownTo
                if (cut != null) {
                    drawPath(p, Unflown, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    val f = Path()
                    for (i in 0..cut.coerceIn(0, marks.path.lastIndex)) { val v = o(marks.path[i][0], marks.path[i][1]); if (i == 0) f.moveTo(v.x, v.y) else f.lineTo(v.x, v.y) }
                    drawPath(f, Flown, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else if (cols != null && cols.size == marks.path.size) {
                    for (i in 1 until marks.path.size) drawLine(Color(cols[i]), o(marks.path[i - 1][0], marks.path[i - 1][1]),
                        o(marks.path[i][0], marks.path[i][1]), 4.dp.toPx(), StrokeCap.Round)
                } else drawPath(p, Track, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            marks.takeoff?.let { drawCircle(Ink, 7.dp.toPx(), o(it.latitude, it.longitude)) }
            marks.goal?.let { g ->
                val v = o(g.lat, g.lon)
                marks.me?.let { m -> drawLine(Goal, o(m.latitude, m.longitude), v, 3.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(24f, 16f))) }
                drawLine(Ink, v, v.copy(y = v.y - 30.dp.toPx()), 3.dp.toPx())
                drawRect(Goal, v.copy(y = v.y - 30.dp.toPx()), androidx.compose.ui.geometry.Size(20.dp.toPx(), 13.dp.toPx()))
            }
            marks.me?.let { drawCircle(Color.White, 11.dp.toPx(), o(it.latitude, it.longitude)); drawCircle(Me, 8.dp.toPx(), o(it.latitude, it.longitude)) }
        }
        Text(Maps.CREDIT, color = Ink, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
            modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp))
        if (marks.airspaces.isNotEmpty()) AirspaceLegend(emptyList(), {}, Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 22.dp))
    }
}
