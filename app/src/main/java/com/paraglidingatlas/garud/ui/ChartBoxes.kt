package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightTally
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.compass
import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.cos
import kotlin.math.sin

// Step 3 (1 Jan 2027): the three small drawings among the plain boxes: wind by height, the height graph and the side
// view. Each is an ordinary tile with its name and one number on top and the drawing under it.

private fun DrawScope.text(m: TextMeasurer, s: String, at: Offset, sizeDp: Float /* px */, color: Color, end: Boolean = false, bold: Boolean = true) {
    if (s.isEmpty()) return
    val r = m.measure(s, TextStyle(color = color, fontSize = (sizeDp / (density * fontScale)).sp, fontFamily = InterTight,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold), maxLines = 1, softWrap = false)
    drawText(r, topLeft = Offset(if (end) at.x - r.size.width else at.x, at.y - r.size.height / 2f))
}

@Composable
internal fun ChartTile(b: PageBox, i: BoxInputs, selected: Boolean, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val t = boxText(b.value, i, u)
    BTile(
        modifier.clearAndSetSemantics {
            contentDescription = b.value.label + ": " + t.value + (if (t.unit.isEmpty()) "" else " " + t.unit) + (t.note?.let { ", $it" } ?: "")
            if (onClick != null) onClick(label = tr("Choose")) { onClick(); true }
        }.then(if (selected) Modifier.background(c.orange, RoundedCornerShape(22.dp)).padding(3.dp) else Modifier),
        onClick = onClick, pad = if (b.units == PageBox.SHORT) 8.dp else 12.dp
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (b.span <= 2) BoxSizing.shortLabel(b.value) else b.value.label, color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
                val head = when (b.value) {
                    BoxValue.WIND_HEIGHT, BoxValue.AIR_STRIP -> ""
                    BoxValue.SIDE_VIEW -> if (i.side == null) "" else u.dist(i.side.lengthM) + " " + u.dist
                    else -> t.value + (if (t.unit.isEmpty()) "" else " " + t.unit)
                }
                if (head.isNotEmpty() && b.span > 2) Text(head, color = c.tx, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterTight, maxLines = 1, softWrap = false)
            }
            val m = rememberTextMeasurer()
            val lift = SafeColours.pick(c.ok, SafeColours.Lift)
            Canvas(Modifier.fillMaxSize().padding(top = 4.dp)) {
                when (b.value) {
                    BoxValue.WIND_HEIGHT -> winds(m, i, u, c.tx, c.mu, c.orange)
                    BoxValue.ALT_GRAPH -> heights(m, i, u, c.tx, c.mu, lift)
                    BoxValue.AIR_STRIP -> airStrip(m, i, u, c.tx, c.mu, c.pulse, c.ln)
                    else -> side(m, i, u, c.tx, c.mu, c.orange, c.warn)
                }
            }
        }
    }
}

/**
 * Pack D: the airspace straight above and below as a strip. Left: a column from 600 m under the glider to 600 m over
 * it, each airspace a red band, the glider a line across the middle. Right: what starts above and what ends below.
 */
private fun DrawScope.airStrip(m: TextMeasurer, i: BoxInputs, u: Units, tx: Color, mu: Color, red: Color, line: Color) {
    val bands = i.airBands
    val font = 13.dp.toPx().coerceAtMost(size.height * 0.3f)
    if (bands == null) { text(m, tr("none saved near"), Offset(0f, size.height / 2), font, mu); return }
    val span = 600.0
    val colW = (size.width * 0.16f).coerceIn(18.dp.toPx(), 44.dp.toPx())
    fun y(altM: Double) = (size.height * (0.5 - (altM - i.altM) / (2 * span))).toFloat().coerceIn(0f, size.height)
    drawRoundRect(line, Offset(0f, 0f), Size(colW, size.height), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
    for (b in bands) {
        val top = y(b.topM); val bottom = y(b.floorM)
        if (bottom - top > 0.5f) drawRect(red.copy(alpha = 0.75f), Offset(0f, top), Size(colW, bottom - top))
    }
    drawLine(tx, Offset(0f, size.height / 2), Offset(colW + 6.dp.toPx(), size.height / 2), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    val ac = com.paraglidingatlas.garud.data.AirColumn
    val x = colW + 12.dp.toPx()
    val inside = ac.inside(bands)
    val up = ac.above(bands)
    val down = ac.below(bands)
    if (inside != null) {
        text(m, tr("Inside {0}", inside.name), Offset(x, size.height * 0.3f), font, red)
        text(m, u.alt(inside.floorM) + " – " + u.alt(inside.topM) + " " + u.alt, Offset(x, size.height * 0.7f), font, tx)
        return
    }
    if (up == null && down == null) { text(m, tr("Nothing above or below you"), Offset(x, size.height / 2), font, mu); return }
    text(m, up?.let { "▲ " + it.name + " · " + u.alt(it.floorM - i.altM) + " " + u.alt } ?: tr("▲ clear above"), Offset(x, size.height * 0.28f), font, if (up != null && up.floorM - i.altM < 150) red else tx)
    text(m, down?.let { "▼ " + it.name + " · " + u.alt(i.altM - it.topM) + " " + u.alt } ?: tr("▼ clear below"), Offset(x, size.height * 0.72f), font, if (down == null) mu else tx)
}

/** One line per band of height, highest first: the height, an arrow the way the wind blows (north up) and the speed. */
private fun DrawScope.winds(m: TextMeasurer, i: BoxInputs, u: Units, tx: Color, mu: Color, mark: Color) {
    val all = i.tally.winds
    if (all.isEmpty()) { text(m, tr("circle once"), Offset(0f, size.height / 2), 13f * density, mu); return }
    val rowMin = 19.dp.toPx()
    val fit = (size.height / rowMin).toInt().coerceAtLeast(1)
    // With more bands than lines, the ones nearest the glider's height are kept.
    val rows = if (all.size <= fit) all else all.sortedBy { kotlin.math.abs(it.floorM + FlightTally.BAND_M / 2 - i.altM) }.take(fit).sortedByDescending { it.floorM }
    val rowH = (size.height / rows.size).coerceAtMost(30.dp.toPx())
    val top = (size.height - rowH * rows.size) / 2
    val fontPx = (rowH * 0.62f).coerceAtMost(15.dp.toPx())
    val maxSpeed = rows.maxOf { it.speed }.coerceAtLeast(3.0)
    val labelW = fontPx * 3.4f
    val speedW = fontPx * (if (i.tally.climbs.isEmpty()) 4.6f else 7.6f) // Pack D: room for the climb
    val barFrom = labelW + rowH * 1.3f
    val barRoom = (size.width - barFrom - speedW).coerceAtLeast(0f)
    rows.forEachIndexed { k, w ->
        val y = top + rowH * (k + 0.5f)
        val here = i.hasFix && i.altM >= w.floorM && i.altM < w.floorM + FlightTally.BAND_M
        val col = if (here) tx else mu
        text(m, u.alt(w.floorM.toDouble()), Offset(0f, y), fontPx, col)
        // The arrow: the way the wind blows, north up.
        val a = Math.toRadians(w.fromDeg + 180.0)
        val r = rowH * 0.36f
        val cx = labelW + rowH * 0.55f
        val tip = Offset(cx + r * sin(a).toFloat(), y - r * cos(a).toFloat())
        val tail = Offset(cx - r * sin(a).toFloat(), y + r * cos(a).toFloat())
        drawLine(if (here) mark else mu, tail, tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        for (side in listOf(-1, 1)) {
            val b = a + Math.PI - side * 0.55
            drawLine(if (here) mark else mu, tip, Offset(tip.x + r * 0.8f * sin(b).toFloat(), tip.y - r * 0.8f * cos(b).toFloat()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
        if (barRoom > 8f) drawRoundRect(col.copy(alpha = if (here) 0.9f else 0.35f), Offset(barFrom, y - rowH * 0.16f),
            Size((barRoom * (w.speed / maxSpeed)).toFloat().coerceAtLeast(3f), rowH * 0.32f), androidx.compose.ui.geometry.CornerRadius(rowH * 0.16f))
        // Pack D: the average climb found circling in this band, before the wind.
        val climb = i.tally.climbs[w.floorM]?.let { u.climb(it.toFloat()) + "  " } ?: ""
        text(m, climb + u.speed(w.speed) + " " + compass(w.fromDeg), Offset(size.width, y), fontPx, col, end = true)
    }
}

/** The height over the last minutes: rising parts in the lift colour, the highest point as a dashed line. */
private fun DrawScope.heights(m: TextMeasurer, i: BoxInputs, u: Units, tx: Color, mu: Color, lift: Color) {
    val h = i.tally.heights
    if (h.size < 2) { text(m, tr("after take-off"), Offset(0f, size.height / 2), 13f * density, mu); return }
    val lo = h.min(); val hi = maxOf(h.max(), lo + 50f)
    val fontPx = 11.dp.toPx()
    val left = fontPx * 3.2f
    val w = size.width - left
    fun x(k: Int) = left + w * k / (h.size - 1).toFloat()
    fun y(v: Float) = size.height - (v - lo) / (hi - lo) * (size.height - 2f) - 1f
    text(m, u.alt(hi.toDouble()), Offset(0f, fontPx * 0.6f), fontPx, mu)
    text(m, u.alt(lo.toDouble()), Offset(0f, size.height - fontPx * 0.6f), fontPx, mu)
    val fill = Path().apply {
        moveTo(x(0), size.height); for (k in h.indices) lineTo(x(k), y(h[k])); lineTo(x(h.size - 1), size.height); close()
    }
    drawPath(fill, tx.copy(alpha = 0.08f))
    val rise = FlightTally.STEP_MS / 1000f * 0.3f
    for (k in 1 until h.size) drawLine(if (h[k] - h[k - 1] >= rise) lift else tx, Offset(x(k - 1), y(h[k - 1])), Offset(x(k), y(h[k])),
        strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(tx, 3.5.dp.toPx(), Offset(x(h.size - 1), y(h.last())))
    val span = (h.size - 1) * FlightTally.STEP_MS / 60_000
    if (span >= 1) text(m, tr("{0} min", span), Offset(size.width, size.height - fontPx * 0.6f), fontPx, mu, end = true, bold = false)
}

/** The ground ahead along the track, the glide line over it and any airspace in the way. */
private fun DrawScope.side(m: TextMeasurer, i: BoxInputs, u: Units, tx: Color, mu: Color, line: Color, warn: Color) {
    val v = i.side
    val ground = v?.ground
    if (v == null || ground == null || !i.hasFix) { text(m, tr("no terrain saved here"), Offset(0f, size.height / 2), 13f * density, mu); return }
    val known = ground.filterNotNull()
    val lo = (known.minOrNull() ?: i.altM) - 30
    val hi = maxOf(i.altM, known.maxOrNull() ?: i.altM) + 120
    val n = ground.size
    fun x(part: Float) = size.width * part
    fun y(h: Double) = (size.height - (h - lo) / (hi - lo) * size.height).toFloat()
    for (s in v.airspaces) {
        val top = y(s.upperM).coerceAtLeast(0f); val bottom = y(s.lowerM).coerceAtMost(size.height)
        if (bottom <= top) continue
        drawRect(warn.copy(alpha = 0.18f), Offset(x(s.from), top), Size(x(s.to) - x(s.from), bottom - top))
        drawLine(warn, Offset(x(s.from), bottom), Offset(x(s.to), bottom), strokeWidth = 1.5.dp.toPx())
        if (bottom - top > 14.dp.toPx()) text(m, s.name.take(14), Offset(x(s.from) + 4.dp.toPx(), bottom - 8.dp.toPx()), 10.dp.toPx(), warn)
    }
    val g = Path()
    var last: Double = known.firstOrNull() ?: lo
    g.moveTo(0f, size.height)
    ground.forEachIndexed { k, h -> last = h ?: last; g.lineTo(x(k / (n - 1f)), y(last)) }
    g.lineTo(size.width, size.height); g.close()
    drawPath(g, mu.copy(alpha = 0.35f))
    // The glide line, to where it meets the ground.
    var endPart = 1f
    for (k in 1 until n) {
        val h = ground[k] ?: continue
        if (SideMaths.lineAt(i, k / (n - 1.0)) <= h) { endPart = k / (n - 1f); break }
    }
    val end = Offset(x(endPart), y(SideMaths.lineAt(i, endPart.toDouble())))
    drawLine(line, Offset(0f, y(i.altM)), end, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
        pathEffect = if (i.slope == null) PathEffect.dashPathEffect(floatArrayOf(10f, 10f)) else null)
    if (endPart < 1f) drawCircle(warn, 5.dp.toPx(), end)
    drawCircle(tx, 4.5.dp.toPx(), Offset(4.5.dp.toPx(), y(i.altM)))
    SideMaths.clearanceM(i)?.let {
        text(m, (if (it < 0) "−" else "") + u.alt(kotlin.math.abs(it)) + " " + u.alt, Offset(size.width, 8.dp.toPx()), 11.dp.toPx(), if (it < 100) warn else mu, end = true)
    }
}
