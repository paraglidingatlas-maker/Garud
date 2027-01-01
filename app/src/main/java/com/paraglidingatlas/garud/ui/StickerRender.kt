package com.paraglidingatlas.garud.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.FlightPhotos
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.data.Sticker
import com.paraglidingatlas.garud.l10n.tr

/*
 * Pack C (chat 34), C1: the flight drawn see-through. With [photo] it is the pilot's own picture, cut to the
 * card's shape, with a dark fade behind the text; without, the figures alone on nothing, to paste into another app.
 */

private const val WHITE = 0xFFFFFFFF.toInt()
private const val SOFT = 0xE6FFFFFF.toInt()
private const val ORANGE = 0xFFFF6A1A.toInt()
private const val SHADE = 0xB0000000.toInt()

/** The flight's altitudes for the height line (barometer when the flight has one, else GPS). */
fun stickerAlts(f: com.paraglidingatlas.garud.data.Flight): List<Float> = f.samples.map { (it.baroAlt ?: it.gpsAlt).toFloat() }

fun renderSticker(context: Context, info: ShareCardInfo, alts: List<Float>, format: ShareCardFormat, photo: Bitmap?): Bitmap {
    val bmp = Bitmap.createBitmap(format.width, format.height, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val l = Sticker.layout(format)
    fun face(id: Int, fallback: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, fallback)
    val heavy = face(R.font.inter_tight_extrabold, Typeface.BOLD)
    val bold = face(R.font.inter_tight_bold, Typeface.BOLD)
    val semi = face(R.font.inter_tight_semibold, Typeface.NORMAL)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    if (photo != null) {
        val src = Sticker.cover(photo.width, photo.height, format.width, format.height)
        cv.drawBitmap(photo, Rect(src.left.toInt(), src.top.toInt(), src.right.toInt(), src.bottom.toInt()),
            Rect(0, 0, format.width, format.height), p)
        // A dark fade behind the figures, and a light one behind the mark.
        p.shader = LinearGradient(0f, l.fadeTop, 0f, format.height.toFloat(), 0x00000000, 0xC8000000.toInt(), Shader.TileMode.CLAMP)
        cv.drawRect(0f, l.fadeTop, format.width.toFloat(), format.height.toFloat(), p)
        p.shader = LinearGradient(0f, 0f, 0f, l.track.bottom + 80f, 0x70000000, 0x00000000, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, format.width.toFloat(), l.track.bottom + 80f, p)
        p.shader = null
    }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(14f, 0f, 3f, SHADE) }
    fun style(tf: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = tf; text.textSize = size; text.color = color; text.textAlign = align
    }

    // The mark: the eagle in its orange square and the name.
    val m = l.mark
    val icon = RectF(m.left, m.top, m.left + m.height, m.bottom)
    p.color = ORANGE
    cv.drawRoundRect(icon, 18f, 18f, p)
    ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)?.let { d ->
        val size = m.height * 1.62f
        cv.save(); cv.clipRect(icon)
        d.setBounds((icon.centerX() - size / 2).toInt(), (icon.centerY() - size / 2).toInt(), (icon.centerX() + size / 2).toInt(), (icon.centerY() + size / 2).toInt())
        d.draw(cv)
        cv.restore()
    }
    style(heavy, 44f, WHITE)
    cv.drawText(tr("Garud"), icon.right + 20f, m.top + m.height / 2 + 16f, text)

    // The track, small, top right: white with the take-off in orange.
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        setShadowLayer(10f, 0f, 2f, SHADE)
    }
    val fitted = ShareCard.fitTrack(ShareCard.thin(info.track, 600), l.track, 12f)
    if (fitted.size >= 2) {
        val path = Path()
        for (i in 0 until fitted.size) if (i == 0) path.moveTo(fitted.xy[0], fitted.xy[1]) else path.lineTo(fitted.xy[2 * i], fitted.xy[2 * i + 1])
        stroke.color = WHITE; stroke.strokeWidth = 7f
        cv.drawPath(path, stroke)
        p.color = ORANGE; cv.drawCircle(fitted.xy[0], fitted.xy[1], 12f, p)
        p.color = WHITE; cv.drawCircle(fitted.xy[2 * (fitted.size - 1)], fitted.xy[2 * (fitted.size - 1) + 1], 9f, p)
    }

    // The site and the date.
    val t = l.title
    style(heavy, 60f, WHITE)
    while (text.measureText(info.site) > t.width && text.textSize > 38f) text.textSize -= 2f
    var site = info.site
    while (site.isNotEmpty() && text.measureText(site) > t.width) site = site.dropLast(1)
    cv.drawText(if (site == info.site) site else "$site…", t.left, t.top + 58f, text)
    style(semi, 32f, SOFT)
    cv.drawText(if (info.sample) tr("Sample flight · {0}", info.date) else info.date, t.left, t.top + 102f, text)

    // Three figures: airtime, distance, highest.
    val figs = listOf(
        Triple(tr("Airtime"), info.airtime, "h"),
        Triple(tr("Distance"), info.distance, info.distanceUnit),
        Triple(tr("Max altitude"), info.maxAlt, info.altUnit)
    )
    figs.forEachIndexed { i, (label, value, unit) ->
        val r = l.figures[i]
        style(bold, 26f, SOFT)
        cv.drawText(label.uppercase(com.paraglidingatlas.garud.data.Lang.locale), r.left, r.top + 30f, text)
        style(semi, 30f, SOFT)
        val unitW = text.measureText(unit) + 10f
        style(heavy, 84f, WHITE)
        text.letterSpacing = -0.02f
        while (text.measureText(value) + unitW > r.width - 12f && text.textSize > 48f) text.textSize -= 2f
        cv.drawText(value, r.left, r.bottom - 14f, text)
        val vw = text.measureText(value)
        text.letterSpacing = 0f
        style(semi, 30f, SOFT)
        cv.drawText(unit, r.left + vw + 10f, r.bottom - 14f, text)
    }

    // The height line, take-off to landing, with a soft fill under it.
    val xy = Sticker.heightLine(alts, l.line)
    if (xy.size >= 4) {
        val line = Path(); val fill = Path()
        fill.moveTo(xy[0], l.line.bottom)
        for (i in 0 until xy.size / 2) {
            if (i == 0) line.moveTo(xy[0], xy[1]) else line.lineTo(xy[2 * i], xy[2 * i + 1])
            fill.lineTo(xy[2 * i], xy[2 * i + 1])
        }
        fill.lineTo(xy[xy.size - 2], l.line.bottom); fill.close()
        p.color = 0x38FFFFFF; cv.drawPath(fill, p)
        stroke.color = WHITE; stroke.strokeWidth = 6f
        cv.drawPath(line, stroke)
    }
    return bmp
}

/** A picked picture, upright and no larger than the card needs. Slow: never on the main thread. */
fun loadStickerPhoto(context: Context, uri: Uri): Bitmap? = try {
    val orientation = context.contentResolver.openInputStream(uri)?.use {
        android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
    } ?: 1
    FlightPhotos.shrink(context, uri, orientation, 2400)
} catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
