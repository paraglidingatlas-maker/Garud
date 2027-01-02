package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Step 29: the new map, drawn on the phone by MapLibre from height data, in the owner's "light relief" look
 * (`docs/design/reach-map/owner-refs/light-relief.webp`). Proved on the debrief map only.
 *
 * Everything the map shows is one style document made here: the ground coloured by height, the shading, water, the
 * main roads, a few names, and the flight on top. Nothing in this file touches Android, so it is tested on a desk
 * computer and the same document can be opened in a browser to look at it.
 *
 * The colours are fitted to the flight: green is the valley floor the pilot landed on, orange is the height he flew
 * at, white is above his highest point. A fixed scale would paint all of the Alps brown and all of Norway green.
 */
object ReliefStyle {
    /** Height data as Terrarium pictures, free and without a key (mapterhorn.com). */
    const val DEM_TILES = "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp"
    /** Water, roads and names from OpenStreetMap in the OpenMapTiles layout, free and without a key (openfreemap.org). */
    const val OSM_TILES = "https://tiles.openfreemap.org/planet"
    const val GLYPHS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"
    const val CREDIT = "© Mapterhorn · OpenFreeMap © OpenMapTiles · Data from OpenStreetMap"

    /** The track where the flight has no colours of its own: a red that reads on green and on orange ground. */
    const val TRACK = 0xFFE0312B.toInt()

    /** Share of the height span, and the colour there. Below 0 and above 1 on purpose: the ends fade out gently. */
    private val RAMP = listOf(
        -0.15 to "#98cd96", 0.0 to "#a6d59f", 0.18 to "#c2e0a3", 0.36 to "#e2e8aa", 0.52 to "#f4e19f",
        0.70 to "#efc07a", 0.86 to "#dc9f60", 1.02 to "#ecd2ac", 1.22 to "#fbf7ee"
    )

    /** The heights the colours run between. */
    class Range(val lo: Double, val hi: Double)

    /**
     * From the heights of the flight: the lowest point (nearly always the landing, so the valley floor) and the
     * highest. A flight that stayed low still gets 600 m of span, so a hill soaring flight is not all one colour.
     */
    fun range(alts: List<Double>): Range {
        val ok = alts.filter { it.isFinite() && it > -500 && it < 9000 }
        if (ok.isEmpty()) return Range(0.0, 1500.0)
        val lo = floor((ok.min() - 50) / 50) * 50
        val hi = ceil(ok.max() / 50) * 50
        return Range(lo, max(hi, lo + 600))
    }

    /** The colour stops as (metres, colour), rising. */
    fun stops(r: Range): List<Pair<Int, String>> {
        val span = r.hi - r.lo
        return RAMP.map { (f, c) -> (r.lo + span * f).roundToInt() to c }
    }

    /** South, west, north, east of the track, with room around it. */
    fun bounds(path: List<DoubleArray>, margin: Double = 0.18): DoubleArray {
        val s = path.minOf { it[0] }; val n = path.maxOf { it[0] }
        val w = path.minOf { it[1] }; val e = path.maxOf { it[1] }
        val dLat = max(n - s, 0.004) * margin; val dLon = max(e - w, 0.006) * margin
        return doubleArrayOf(s - dLat, w - dLon, n + dLat, e + dLon)
    }

    /**
     * A zoom that shows [b] in a map of [widthDp] by [heightDp]. MapLibre counts zoom on 512-dot tiles, one less than
     * the old map's number for the same picture.
     */
    fun zoom(b: DoubleArray, widthDp: Double, heightDp: Double): Double {
        fun y(lat: Double) = ln(kotlin.math.tan(Math.PI / 4 + Math.toRadians(lat.coerceIn(-85.0, 85.0)) / 2))
        val fx = ((b[3] - b[1]) / 360.0).coerceAtLeast(1e-9)
        val fy = ((y(b[2]) - y(b[0])) / (2 * Math.PI)).coerceAtLeast(1e-9)
        return min(log2(widthDp / 512.0 / fx), log2(heightDp / 512.0 / fy)).coerceIn(5.0, 15.0)
    }

    private fun arr(vararg v: Any?): JSONArray = JSONArray().apply { v.forEach { put(it) } }
    private fun hex(argb: Int) = "#%06x".format(argb and 0xFFFFFF)

    /**
     * The flight as map data: one line per run of one colour ("c"), and the points: take-off ("k" = "to"), landing
     * ("ld") and photos ("ph").
     */
    fun flight(path: List<DoubleArray>, colours: List<Int>?, photos: List<DoubleArray>): Pair<JSONObject, JSONObject> {
        val lines = JSONArray()
        fun line(from: Int, to: Int, colour: Int) {
            if (to <= from) return
            val xy = JSONArray()
            for (i in from..to) xy.put(arr(path[i][1], path[i][0]))
            lines.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("c", hex(colour)))
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", xy)))
        }
        if (path.size >= 2) {
            if (colours == null || colours.size != path.size) line(0, path.lastIndex, TRACK)
            else {
                // The colour of a stretch is that of the point it ends on, as on the old map.
                var from = 0
                for (i in 2..path.lastIndex) if (colours[i] != colours[i - 1]) { line(from, i - 1, colours[i - 1]); from = i - 1 }
                line(from, path.lastIndex, colours[path.lastIndex])
            }
        }
        val pts = JSONArray()
        fun point(p: DoubleArray, kind: String) {
            pts.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("k", kind))
                .put("geometry", JSONObject().put("type", "Point").put("coordinates", arr(p[1], p[0]))))
        }
        path.firstOrNull()?.let { point(it, "to") }
        if (path.size >= 2) point(path.last(), "ld")
        photos.forEach { point(it, "ph") }
        fun fc(f: JSONArray) = JSONObject().put("type", "FeatureCollection").put("features", f)
        return fc(lines) to fc(pts)
    }

    /** The whole map as one MapLibre style document. */
    fun json(r: Range, path: List<DoubleArray> = emptyList(), colours: List<Int>? = null, photos: List<DoubleArray> = emptyList()): String {
        val (lines, points) = flight(path, colours, photos)
        val name = arr("coalesce", arr("get", "name:latin"), arr("get", "name"))
        val plain = arr("Noto Sans Regular"); val bold = arr("Noto Sans Bold"); val italic = arr("Noto Sans Italic")
        fun dem() = JSONObject().put("type", "raster-dem").put("tiles", arr(DEM_TILES)).put("encoding", "terrarium")
            .put("tileSize", 512).put("maxzoom", 12)
        val sources = JSONObject()
            .put("dem", dem())
            .put("dem2", dem()) // the shading keeps its own copy: one source cannot feed both layers safely
            .put("osm", JSONObject().put("type", "vector").put("url", OSM_TILES))
            .put("track", JSONObject().put("type", "geojson").put("data", lines))
            .put("marks", JSONObject().put("type", "geojson").put("data", points))

        val tint = arr("interpolate", arr("linear"), arr("elevation"))
        stops(r).forEach { (m, c) -> tint.put(m); tint.put(c) }

        val layers = JSONArray()
        fun layer(id: String, type: String, source: String?, sourceLayer: String? = null, build: JSONObject.() -> Unit = {}) {
            val l = JSONObject().put("id", id).put("type", type)
            source?.let { l.put("source", it) }
            sourceLayer?.let { l.put("source-layer", it) }
            l.build(); layers.put(l)
        }
        fun byZoom(vararg zv: Double) = arr("interpolate", arr("linear"), arr("zoom")).apply { zv.forEach { put(it) } }

        layer("bg", "background", null) { put("paint", JSONObject().put("background-color", "#cfe5c4")) }
        layer("tint", "color-relief", "dem") { put("paint", JSONObject().put("color-relief-color", tint)) }
        layer("ice", "fill", "osm", "landcover") {
            put("filter", arr("==", arr("get", "class"), "ice"))
            put("paint", JSONObject().put("fill-color", "#ffffff").put("fill-opacity", 0.7))
        }
        layer("shade", "hillshade", "dem2") {
            put("paint", JSONObject().put("hillshade-method", "multidirectional").put("hillshade-exaggeration", 0.22)
                .put("hillshade-shadow-color", "#55665b").put("hillshade-highlight-color", "rgba(255,255,255,0.45)")
                .put("hillshade-accent-color", "#5a4a32"))
        }
        layer("river", "line", "osm", "waterway") {
            put("minzoom", 9)
            put("filter", arr("in", arr("get", "class"), arr("literal", arr("river", "canal"))))
            put("paint", JSONObject().put("line-color", "#86cbe3").put("line-width", byZoom(9.0, 0.6, 14.0, 2.2)))
        }
        layer("water-glow", "line", "osm", "water") {
            put("paint", JSONObject().put("line-color", "#74c2df").put("line-width", 5).put("line-blur", 5).put("line-opacity", 0.55))
        }
        layer("water", "fill", "osm", "water") {
            put("paint", JSONObject().put("fill-color", "#d6f1fa").put("fill-outline-color", "#86cbe3"))
        }
        layer("road", "line", "osm", "transportation") {
            put("minzoom", 8)
            put("filter", arr("all", arr("in", arr("get", "class"), arr("literal", arr("motorway", "trunk", "primary", "secondary"))),
                arr("!=", arr("get", "brunnel"), "tunnel")))
            put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
            put("paint", JSONObject().put("line-color", "#ffffff").put("line-opacity", 0.8).put("line-width", byZoom(8.0, 0.5, 12.0, 1.4, 15.0, 3.0)))
        }
        // The flight: white under the colour, so it reads on any ground.
        layer("track-edge", "line", "track") {
            put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
            put("paint", JSONObject().put("line-color", "#ffffff").put("line-width", 6.5))
        }
        layer("track-line", "line", "track") {
            put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
            put("paint", JSONObject().put("line-color", arr("get", "c")).put("line-width", 3.5))
        }
        layer("peak", "symbol", "osm", "mountain_peak") {
            put("minzoom", 9.5)
            put("filter", arr("<=", arr("get", "rank"), 2))
            put("layout", JSONObject()
                .put("text-field", arr("case", arr("has", "ele"), arr("concat", name, "\n", arr("to-string", arr("get", "ele")), " m"), name))
                .put("text-font", italic).put("text-size", 11).put("text-anchor", "top").put("text-offset", arr(0, 0.4)).put("text-max-width", 7))
            put("paint", JSONObject().put("text-color", "#4a3a22").put("text-halo-color", "rgba(255,255,255,0.85)").put("text-halo-width", 1.4))
        }
        layer("lake-name", "symbol", "osm", "water_name") {
            put("minzoom", 8)
            put("filter", arr("==", arr("geometry-type"), "Point"))
            put("layout", JSONObject().put("text-field", name).put("text-font", italic).put("text-size", 11).put("text-max-width", 6))
            put("paint", JSONObject().put("text-color", "#2f7f9c").put("text-halo-color", "rgba(255,255,255,0.8)").put("text-halo-width", 1.2))
        }
        layer("place", "symbol", "osm", "place") {
            put("filter", arr("any", arr("in", arr("get", "class"), arr("literal", arr("city", "town"))),
                arr("all", arr("==", arr("get", "class"), "village"), arr(">=", arr("zoom"), 10.5))))
            put("layout", JSONObject().put("text-field", name)
                .put("text-font", arr("case", arr("==", arr("get", "class"), "city"), arr("literal", bold), arr("literal", plain)))
                .put("text-size", arr("match", arr("get", "class"), "city", 14, "town", 12.5, 11))
                .put("text-max-width", 8).put("symbol-sort-key", arr("get", "rank")))
            put("paint", JSONObject().put("text-color", "#2b3a33").put("text-halo-color", "rgba(255,255,255,0.9)").put("text-halo-width", 1.5))
        }
        // Take-off as a dark dot, landing as a ring, photos as white discs with a dark lens: as on the old map.
        layer("marks", "circle", "marks") {
            put("paint", JSONObject()
                .put("circle-radius", arr("match", arr("get", "k"), "ph", 5, 6))
                .put("circle-color", arr("match", arr("get", "k"), "to", "#14171c", "ld", "#ffffff", "#14171c"))
                .put("circle-stroke-color", arr("match", arr("get", "k"), "ld", "#14171c", "#ffffff"))
                .put("circle-stroke-width", arr("match", arr("get", "k"), "ld", 3, 2.5)))
        }
        return JSONObject().put("version", 8).put("name", "Garud light relief").put("glyphs", GLYPHS)
            .put("sources", sources).put("layers", layers).toString()
    }
}
