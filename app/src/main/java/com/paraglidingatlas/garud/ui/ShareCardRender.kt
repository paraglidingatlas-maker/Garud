package com.paraglidingatlas.garud.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.CardRect
import com.paraglidingatlas.garud.data.ClimbUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.l10n.tr

/** Everything the share card shows, already in the pilot's units. */
data class ShareCardInfo(
    val site: String,
    val date: String,
    val airtime: String,
    val distance: String, val distanceUnit: String,
    val maxAlt: String, val altUnit: String,
    val bestClimb: String, val climbUnit: String,
    val avgPulse: Int?,
    /** lat, lon pairs, take-off first. */
    val track: List<DoubleArray>,
    val miles: Boolean,
    val sample: Boolean
)

/** Draws the share card into a new bitmap with Android's Canvas. [pulse] adds the "Average pulse" line. */
fun renderShareCard(context: Context, info: ShareCardInfo, format: ShareCardFormat, c: BentoColors, pulse: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(format.width, format.height, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val withPulse = pulse && info.avgPulse != null
    val l = ShareCard.layout(format, withPulse)
    val heavy = font(context, R.font.inter_tight_extrabold, Typeface.BOLD)
    val bold = font(context, R.font.inter_tight_bold, Typeface.BOLD)
    val semi = font(context, R.font.inter_tight_semibold, Typeface.NORMAL)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val text = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = 40f

    cv.drawColor(c.bg.toArgb())

    // Header: the eagle in its orange square, "Garud", the date on the right.
    val h = l.header
    val icon = RectF(h.left, h.top, h.left + h.height, h.bottom)
    fill.color = c.orange.toArgb()
    cv.drawRoundRect(icon, 18f, 18f, fill)
    ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)?.let { d ->
        val size = h.height * 1.62f
        val cx = icon.centerX(); val cy = icon.centerY()
        cv.save(); cv.clipRect(icon)
        d.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
        d.draw(cv)
        cv.restore()
    }
    style(text, heavy, 44f, c.tx)
    cv.drawText(tr("Garud"), icon.right + 20f, h.top + h.height / 2 + 16f, text)
    style(text, bold, 30f, c.mu)
    text.textAlign = Paint.Align.RIGHT
    val dateLine = if (info.sample) tr("Sample flight · {0}", info.date) else info.date
    cv.drawText(dateLine, h.right, h.top + h.height / 2 + 11f, text)
    text.textAlign = Paint.Align.LEFT

    // Site name, shrunk to fit on one line.
    style(text, heavy, 64f, c.tx)
    text.letterSpacing = -0.02f
    fitText(text, info.site, l.title.width, 40f)
    cv.drawText(ellipsize(text, info.site, l.title.width), l.title.left, l.title.bottom - 14f, text)
    text.letterSpacing = 0f

    // The track, to scale, on a plain tile.
    val tr = l.track
    tile(cv, fill, tr, c.tile, radius)
    val fitted = ShareCard.fitTrack(ShareCard.thin(info.track), tr, 70f)
    if (fitted.size >= 2) {
        val path = Path()
        for (i in 0 until fitted.size) {
            val x = fitted.xy[2 * i]; val y = fitted.xy[2 * i + 1]
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        line.color = c.orange.copy(alpha = 0.18f).toArgb(); line.strokeWidth = 22f; cv.drawPath(path, line)
        line.color = c.orange.toArgb(); line.strokeWidth = 7f; cv.drawPath(path, line)

        // Landing: a ring in green; take-off: a triangle in ink, drawn last so it stays on top.
        val lx = fitted.xy[2 * (fitted.size - 1)]; val ly = fitted.xy[2 * (fitted.size - 1) + 1]
        fill.color = c.tile.toArgb(); cv.drawCircle(lx, ly, 20f, fill)
        fill.color = c.ok.toArgb(); cv.drawCircle(lx, ly, 16f, fill)
        fill.color = c.tile.toArgb(); cv.drawCircle(lx, ly, 7f, fill)
        triangle(cv, fill, fitted.xy[0], fitted.xy[1], 22f, c.tile, c.tx)

        // Legend bottom left, scale bar bottom right.
        val base = tr.bottom - 34f
        triangle(cv, fill, tr.left + 44f, base - 10f, 13f, c.tile, c.tx)
        style(text, bold, 26f, c.mu)
        cv.drawText(tr("Take-off"), tr.left + 66f, base, text)
        val lx2 = tr.left + 66f + text.measureText(tr("Take-off")) + 40f
        fill.color = c.ok.toArgb(); cv.drawCircle(lx2, base - 9f, 11f, fill)
        fill.color = c.tile.toArgb(); cv.drawCircle(lx2, base - 9f, 4.5f, fill)
        cv.drawText(tr("Landing"), lx2 + 22f, base, text)

        val unitM = if (info.miles) 1609.344 else 1000.0
        val (value, px) = ShareCard.scaleBar(fitted.metresPerPx, tr.width * 0.28f, unitM)
        val label = ShareCard.scaleText(value, info.miles)
        val x1 = tr.right - 44f
        val x0 = x1 - px
        line.color = c.tx.toArgb(); line.strokeWidth = 5f; line.strokeCap = Paint.Cap.BUTT
        cv.drawLine(x0, base, x1, base, line)
        cv.drawLine(x0, base - 14f, x0, base + 2.5f, line)
        cv.drawLine(x1, base - 14f, x1, base + 2.5f, line)
        text.textAlign = Paint.Align.CENTER
        style(text, bold, 26f, c.tx)
        cv.drawText(label, (x0 + x1) / 2, base - 20f, text)
        text.textAlign = Paint.Align.LEFT
    }

    // Airtime, big, on the dark hero tile.
    val hero = l.hero
    tile(cv, fill, hero, c.hero, radius)
    val grey = Color(0xFF9BA3AF)
    style(text, semi, 30f, grey)
    cv.drawText(tr("Airtime"), hero.left + 36f, hero.top + 64f, text)
    style(text, heavy, 170f, Color.White)
    text.letterSpacing = -0.03f
    fitText(text, info.airtime, hero.width - 72f, 80f)
    cv.drawText(info.airtime, hero.left + 32f, hero.bottom - 92f, text)
    text.letterSpacing = 0f
    style(text, semi, 30f, grey)
    cv.drawText(tr("hours : minutes"), hero.left + 36f, hero.bottom - 40f, text)

    // Three stats, label left and value right.
    val stats = listOf(
        Triple(tr("Distance"), info.distance to info.distanceUnit, c.tx),
        Triple(tr("Max altitude"), info.maxAlt to info.altUnit, c.sky),
        Triple(tr("Best climb"), info.bestClimb to info.climbUnit, c.ok)
    )
    stats.forEachIndexed { i, (label, v, col) ->
        val r = l.stats[i]
        tile(cv, fill, r, c.tile, 32f)
        val mid = r.top + r.height / 2
        style(text, semi, 28f, c.mu)
        cv.drawText(label, r.left + 28f, mid + 10f, text)
        style(text, semi, 26f, c.mu)
        val unitW = text.measureText(v.second)
        text.textAlign = Paint.Align.RIGHT
        cv.drawText(v.second, r.right - 26f, mid + 18f, text)
        style(text, heavy, 56f, col)
        text.textAlign = Paint.Align.RIGHT
        cv.drawText(v.first, r.right - 26f - unitW - 10f, mid + 20f, text)
        text.textAlign = Paint.Align.LEFT
    }

    // Optional pulse line.
    l.pulse?.let { r ->
        tile(cv, fill, r, c.tile, 32f)
        fill.color = c.pulse.toArgb()
        cv.drawCircle(r.left + 40f, r.top + r.height / 2, 11f, fill)
        style(text, bold, 32f, c.tx)
        cv.drawText(tr("Average pulse {0} bpm", info.avgPulse), r.left + 66f, r.top + r.height / 2 + 11f, text)
    }
    return bmp
}

private fun font(context: Context, id: Int, fallback: Int): Typeface =
    runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, fallback)

private fun style(p: Paint, face: Typeface, size: Float, color: Color) {
    p.typeface = face; p.textSize = size; p.color = color.toArgb(); p.textAlign = Paint.Align.LEFT
}

private fun tile(cv: Canvas, p: Paint, r: CardRect, color: Color, radius: Float) {
    p.color = color.toArgb()
    cv.drawRoundRect(RectF(r.left, r.top, r.right, r.bottom), radius, radius, p)
}

private fun triangle(cv: Canvas, p: Paint, x: Float, y: Float, s: Float, inner: Color, edge: Color) {
    val outer = Path().apply { moveTo(x, y - s * 1.15f); lineTo(x + s, y + s * 0.7f); lineTo(x - s, y + s * 0.7f); close() }
    p.color = edge.toArgb(); cv.drawPath(outer, p)
    val k = 0.45f
    val inn = Path().apply { moveTo(x, y - s * 1.15f * k); lineTo(x + s * k, y + s * 0.7f * k); lineTo(x - s * k, y + s * 0.7f * k); close() }
    p.color = inner.toArgb(); cv.drawPath(inn, p)
}

/** Shrinks the paint's text size until [s] fits [width], down to [min]. */
private fun fitText(p: Paint, s: String, width: Float, min: Float) {
    while (p.measureText(s) > width && p.textSize > min) p.textSize -= 2f
}

private fun ellipsize(p: Paint, s: String, width: Float): String {
    if (p.measureText(s) <= width) return s
    var t = s
    while (t.isNotEmpty() && p.measureText("$t…") > width) t = t.dropLast(1)
    return "$t…"
}

/** The card's details from a flight, in the pilot's units. */
fun shareCardInfo(f: com.paraglidingatlas.garud.data.Flight, u: Units, places: List<com.paraglidingatlas.garud.data.Place>): ShareCardInfo {
    val s = f.summary
    val first = f.samples.first()
    return ShareCardInfo(
        site = ShareCard.siteName(first.lat, first.lon, places),
        date = ShareCard.dateText(s.startMs),
        airtime = ShareCard.airtime(s.durationS),
        distance = u.dist(s.distanceKm * 1000.0), distanceUnit = u.dist,
        maxAlt = u.alt(s.maxAltM.toDouble()), altUnit = u.alt,
        bestClimb = u.climb(s.maxClimb), climbUnit = if (u.climbUnit == ClimbUnit.MS) "m/s" else tr("×100 ft/min"),
        avgPulse = s.avgHr,
        track = f.samples.map { doubleArrayOf(it.lat, it.lon) },
        miles = u.distUnit == DistUnit.MI,
        sample = com.paraglidingatlas.garud.data.DemoFlights.isDemo(s.id)
    )
}
