package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import com.paraglidingatlas.garud.l10n.tr

/** The two image sizes of the share card, in pixels. */
enum class ShareCardFormat(val width: Int, val height: Int, val label: String, val fileName: String) {
    POST(1080, 1350, tr("Post"), "garud-flight-post.png"),
    STORY(1080, 1920, tr("Story"), "garud-flight-story.png")
}

/** A rectangle on the card, in pixels from the top left. */
data class CardRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    fun inside(w: Int, h: Int) = left >= 0 && top >= 0 && right <= w && bottom <= h && width > 0 && height > 0
}

/** Where each part of the card goes. [stats] are distance, max altitude and best climb, top to bottom. */
data class ShareCardLayout(
    val header: CardRect,
    val title: CardRect,
    val track: CardRect,
    val hero: CardRect,
    val stats: List<CardRect>,
    val pulse: CardRect?
)

/** The track fitted into a box: x, y pairs in pixels, and how many metres one pixel is. */
class FittedTrack(val xy: FloatArray, val metresPerPx: Double) {
    val size: Int get() = xy.size / 2
}

/**
 * Layout maths for the share card (P1): pure, so it can be tested. The image itself is drawn with Android's
 * Canvas in ui/ShareCardRender.kt. No map tiles: the track is drawn to scale on a plain tile.
 */
object ShareCard {
    private const val M = 64f
    private const val GAP = 24f
    private const val HEADER = 72f
    private const val TITLE = 76f
    private const val BOTTOM = 360f
    private const val PULSE = 64f
    /** The story keeps clear of the top and bottom ~200 px, where Instagram puts its own buttons. */
    private const val STORY_SAFE = 200f

    fun layout(format: ShareCardFormat, pulse: Boolean): ShareCardLayout {
        val w = format.width.toFloat()
        val h = format.height.toFloat()
        val top = if (format == ShareCardFormat.STORY) STORY_SAFE else M
        val bottomEdge = h - (if (format == ShareCardFormat.STORY) STORY_SAFE else M)
        val inner = w - 2 * M
        val header = CardRect(M, top, inner, HEADER)
        val title = CardRect(M, header.bottom + GAP, inner, TITLE)
        val pulseRect = if (pulse) CardRect(M, bottomEdge - PULSE, inner, PULSE) else null
        val blockBottom = pulseRect?.let { it.top - GAP } ?: bottomEdge
        val blockTop = blockBottom - BOTTOM
        val heroW = (inner - GAP) / 2
        val hero = CardRect(M, blockTop, heroW, BOTTOM)
        val statH = (BOTTOM - 2 * GAP) / 3
        val stats = (0 until 3).map { CardRect(M + heroW + GAP, blockTop + it * (statH + GAP), inner - heroW - GAP, statH) }
        val trackTop = title.bottom + GAP
        val track = CardRect(M, trackTop, inner, blockTop - GAP - trackTop)
        return ShareCardLayout(header, title, track, hero, stats, pulseRect)
    }

    /** At most [max] points, evenly picked, always keeping the first and the last. */
    fun thin(points: List<DoubleArray>, max: Int = 1500): List<DoubleArray> {
        if (points.size <= max) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return (0 until max).map { if (it == max - 1) points.last() else points[(it * step).toInt()] }
    }

    /**
     * Fits the track (lat, lon pairs) into [box] less [pad] on every side, north up, keeping its true shape: one
     * scale for both directions (local metres, longitude shrunk by the cosine of the latitude), centred.
     */
    fun fitTrack(points: List<DoubleArray>, box: CardRect, pad: Float): FittedTrack {
        if (points.isEmpty()) return FittedTrack(FloatArray(0), 1.0)
        val lat0 = points.sumOf { it[0] } / points.size
        val kx = 111_320.0 * cos(Math.toRadians(lat0))
        val ky = 110_540.0
        val xs = DoubleArray(points.size) { points[it][1] * kx }
        val ys = DoubleArray(points.size) { points[it][0] * ky }
        val x0 = xs.min(); val x1 = xs.max(); val y0 = ys.min(); val y1 = ys.max()
        val spanX = max(x1 - x0, 1.0)
        val spanY = max(y1 - y0, 1.0)
        val availW = (box.width - 2 * pad).coerceAtLeast(1f)
        val availH = (box.height - 2 * pad).coerceAtLeast(1f)
        val scale = min(availW / spanX, availH / spanY) // pixels per metre
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        val mx = box.left + box.width / 2; val my = box.top + box.height / 2
        val out = FloatArray(points.size * 2)
        for (i in points.indices) {
            out[2 * i] = (mx + (xs[i] - cx) * scale).toFloat()
            out[2 * i + 1] = (my - (ys[i] - cy) * scale).toFloat()
        }
        return FittedTrack(out, 1 / scale)
    }

    /**
     * A round scale-bar length no longer than [maxPx]: 1, 2 or 5 times a power of ten in the pilot's distance
     * unit ([unitM] metres each; values under one unit allowed). Returns (value in units, length in pixels).
     */
    fun scaleBar(metresPerPx: Double, maxPx: Float, unitM: Double): Pair<Double, Float> {
        val maxUnits = maxPx * metresPerPx / unitM
        var best = 0.01
        for (exp in -2..4) for (m in listOf(1.0, 2.0, 5.0)) {
            val v = m * Math.pow(10.0, exp.toDouble())
            if (v <= maxUnits) best = max(best, v)
        }
        return best to (best * unitM / metresPerPx).toFloat()
    }

    /** "2 km", "500 m" style text for a scale-bar value. Under one km (or mile) metric shows metres. */
    fun scaleText(value: Double, miles: Boolean): String = when {
        miles -> "${trim(value)} mi"
        value < 1 -> "${(value * 1000).toInt()} m"
        else -> "${trim(value)} km"
    }

    private fun trim(v: Double) =
        java.math.BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /**
     * The site's name: the nearest saved place within [withinKm] of take-off, else take-off rounded to
     * two decimals (about 1 km), e.g. "0.67° S, 35.52° E".
     */
    fun siteName(lat: Double, lon: Double, places: List<Place>, withinKm: Double = 10.0): String {
        val near = places.minByOrNull { Stats.haversine(lat, lon, it.lat, it.lon) }
        if (near != null && Stats.haversine(lat, lon, near.lat, near.lon) <= withinKm * 1000) return near.name
        return String.format(Locale.US, "%.2f° %s, %.2f° %s", abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W")
    }

    /** "24 December 2026". */
    fun dateText(ms: Long): String = SimpleDateFormat("d MMMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

    /** "2:14" hours and minutes. */
    fun airtime(seconds: Long): String = String.format(Locale.US, "%d:%02d", seconds / 3600, (seconds % 3600) / 60)
}
