package com.paraglidingatlas.garud.data

import kotlin.math.max
import kotlin.math.min

/*
 * Pack C (chat 34), C1: the flight as a sticker. The figures, the height line and the track drawn see-through, to
 * lay over the pilot's own photo or to paste into another app. The layout maths is here, pure; the drawing is in
 * ui/StickerRender.kt.
 */

/** What the share screen makes: the plain card, the pilot's photo with the figures on it, or the figures alone. */
enum class ShareKind { CARD, PHOTO, STICKER }

/** Where the parts of the sticker go, in pixels from the top left of the image. */
data class StickerLayout(
    val mark: CardRect, val track: CardRect, val title: CardRect, val figures: List<CardRect>, val line: CardRect,
    /** Where the dark fade behind the text starts (photo only). */
    val fadeTop: Float
)

object Sticker {
    private const val M = 64f
    private const val STORY_SAFE = 200f

    fun layout(format: ShareCardFormat): StickerLayout {
        val w = format.width.toFloat(); val h = format.height.toFloat()
        val story = format == ShareCardFormat.STORY
        val top = if (story) STORY_SAFE else M
        val bottom = h - (if (story) STORY_SAFE else M)
        val inner = w - 2 * M
        val line = CardRect(M, bottom - 170f, inner, 170f)
        val figH = 150f
        val figTop = line.top - 28f - figH
        val colW = inner / 3
        val figures = (0 until 3).map { CardRect(M + it * colW, figTop, colW, figH) }
        val title = CardRect(M, figTop - 24f - 110f, inner, 110f)
        val mark = CardRect(M, top, 320f, 72f)
        val track = CardRect(w - M - 240f, top, 240f, 240f)
        return StickerLayout(mark, track, title, figures, line, title.top - 160f)
    }

    /**
     * The part of a photo [pw] by [ph] that fills a card [cw] by [ch] without stretching: the middle of the photo,
     * cut to the card's shape. Left, top, width and height in photo pixels.
     */
    fun cover(pw: Int, ph: Int, cw: Int, ch: Int): CardRect {
        if (pw <= 0 || ph <= 0 || cw <= 0 || ch <= 0) return CardRect(0f, 0f, 0f, 0f)
        val scale = min(pw.toFloat() / cw, ph.toFloat() / ch)
        val w = cw * scale; val h = ch * scale
        return CardRect((pw - w) / 2, (ph - h) / 2, w, h)
    }

    /**
     * The height line: [alts] in time order as x, y pairs across [box], the highest point at its top and the lowest
     * at its bottom, thinned to at most [points]. A flat flight draws a line through the middle.
     */
    fun heightLine(alts: List<Float>, box: CardRect, points: Int = 360): FloatArray {
        if (alts.size < 2) return FloatArray(0)
        val n = min(alts.size, max(points, 2))
        val lo = alts.min(); val hi = alts.max()
        val span = hi - lo
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            val a = alts[if (i == n - 1) alts.lastIndex else (i.toLong() * (alts.size - 1) / (n - 1)).toInt()]
            out[2 * i] = box.left + box.width * i / (n - 1)
            out[2 * i + 1] = if (span <= 0f) box.top + box.height / 2 else box.bottom - box.height * (a - lo) / span
        }
        return out
    }
}
