package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.DialMaths
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.RingMaths
import com.paraglidingatlas.garud.data.WindSide
import com.paraglidingatlas.garud.l10n.tr
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// The owner's two instruments (designs of chat 14, docs/design/flight-mockup), as boxes for the custom flight pages:
// the wind and direction ring (idea from a sailing display) and the speed dial (from his "Speed Tile Proto").
// Drawn in today's look: the dark hero tile, Inter Tight, the app's own green, orange, sky and pink.

private val WindYellow = Color(0xFFFFD24D)
private val TakeoffTeal = Color(0xFF3DDBB0)
private val RingLift = Color(0xFF0E9F7E)
private val RingLiftLight = Color(0xFF2FD3A6)
private val Ink = Color(0xFF0A0B0D)

/** Where the text's box sits on its anchor point. */
private enum class Anchor { CENTER, START, END }

private fun DrawScope.label(
    m: TextMeasurer, text: String, at: Offset, sizePx: Float, color: Color,
    weight: FontWeight = FontWeight.ExtraBold, anchor: Anchor = Anchor.CENTER, spacingEm: Float = 0f
) {
    if (sizePx < 6f || text.isEmpty()) return
    val sp = (sizePx / (density * fontScale)).sp
    val r = m.measure(text, TextStyle(color = color, fontSize = sp, fontWeight = weight, fontFamily = InterTight,
        letterSpacing = (spacingEm * sizePx / (density * fontScale)).sp), maxLines = 1, softWrap = false)
    val x = when (anchor) { Anchor.CENTER -> at.x - r.size.width / 2f; Anchor.START -> at.x; Anchor.END -> at.x - r.size.width }
    drawText(r, topLeft = Offset(x, at.y - r.size.height / 2f))
}

/** A box that is a drawing: the ring or the dial. */
@Composable
internal fun InstrumentTile(b: PageBox, i: BoxInputs, selected: Boolean, modifier: Modifier, onClick: (() -> Unit)?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val t = boxText(b.value, i, u)
    val slow = b.value == BoxValue.SPEED_DIAL && DialMaths.slow(i.airspeedMs?.times(3.6), i.flying)
    val sink = SafeColours.pick(c.orange, SafeColours.Sink)
    val bg = if (slow) Brush.linearGradient(listOf(sink, lerp(sink, Color.Black, 0.18f))) else Brush.linearGradient(listOf(c.hero, c.hero))
    Box(
        modifier
            .clearAndSetSemantics {
                contentDescription = b.value.label + ": " + t.value + " " + t.unit + (t.note?.let { ", $it" } ?: "") +
                    (if (slow) ", " + tr("slow") else "")
                if (onClick != null) onClick(label = tr("Choose")) { onClick(); true }
            }
            .then(if (selected) Modifier.background(c.orange, RoundedCornerShape(22.dp)).padding(3.dp) else Modifier)
            .clip(RoundedCornerShape(22.dp)).background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) {
        if (b.value == BoxValue.RING) Ring(i) else SpeedDial(i, slow)
    }
}

// ---------- the wind and direction ring ----------

@Composable
private fun Ring(i: BoxInputs) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val m = rememberTextMeasurer()
    val air = airOf(i.climb)
    val lift = SafeColours.pick(RingLift, SafeColours.Lift)
    val liftLight = SafeColours.pick(RingLiftLight, lerp(SafeColours.Lift, Color.White, 0.3f))
    val sink = SafeColours.pick(c.orange, SafeColours.Sink)
    val track = i.trackDeg ?: 0.0
    val climbText = u.climb(i.climb)
    val kind = when (air) { Air.LIFT -> tr("Climbing"); Air.SINK -> tr("Strong sink"); Air.NEUTRAL -> if (i.climb >= 0f) tr("Climb") else tr("Sink") }
    val avgText = i.avg30?.let { "${u.climb} · 30 s ${u.climb(it)}" } ?: u.climb
    val wind = i.wind
    val windSide = wind?.let {
        when (RingMaths.windSide(it.fromDeg, track)) {
            WindSide.HEAD -> tr("head"); WindSide.TAIL -> tr("tail"); WindSide.LEFT -> tr("from left"); WindSide.RIGHT -> tr("from right")
        }
    }
    val windText = wind?.let { u.speed(it.speed) }
    val heading = i.trackDeg?.let { String.format(java.util.Locale.US, "%03d°", ((it.roundToInt() % 360) + 360) % 360) }
    val speedUnit = u.speed
    Canvas(Modifier.fillMaxSize()) {
        val side = min(size.width, size.height)
        val k = side / 300f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val small = side < 170.dp.toPx()
        fun pt(r: Float, brg: Double): Offset {
            val a = Math.toRadians(brg - track)
            return Offset(cx + r * k * sin(a).toFloat(), cy - r * k * cos(a).toFloat())
        }
        fun tri(brg: Double, tipR: Float, baseR: Float, half: Double) = Path().apply {
            val t = pt(tipR, brg); val l = pt(baseR, brg - half); val r = pt(baseR, brg + half)
            moveTo(t.x, t.y); lineTo(l.x, l.y); lineTo(r.x, r.y); close()
        }
        val centre = Offset(cx, cy)
        // The disc: filled and softly lit in lift and in strong sink, a faint plate otherwise.
        when (air) {
            Air.NEUTRAL -> drawCircle(Color.White.copy(alpha = 0.07f), 90f * k, centre)
            else -> {
                val main = if (air == Air.LIFT) lift else sink
                val light = if (air == Air.LIFT) liftLight else lerp(sink, Color.White, 0.25f)
                drawCircle(Brush.radialGradient(listOf(main.copy(alpha = 0.55f), main.copy(alpha = 0f)), centre, 128f * k), 128f * k, centre)
                drawCircle(Brush.radialGradient(listOf(light, main), Offset(cx - 34f * k, cy - 42f * k), 150f * k), 90f * k, centre)
            }
        }
        // The compass turns under a fixed pointer: the track is always at the top.
        var d = 0
        while (d < 360) {
            val nearLetter = d % 90 <= 5 || d % 90 >= 85
            if (!nearLetter) {
                val big = d % 30 == 0
                drawLine(Color.White.copy(alpha = if (big) 0.75f else 0.3f), pt(if (big) 104f else 111f, d.toDouble()), pt(120f, d.toDouble()),
                    strokeWidth = (if (big) 3f else 2f) * k, cap = StrokeCap.Round)
            }
            d += 5
        }
        listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (t, deg) ->
            label(m, t, pt(112f, deg), 22f * k, if (deg == 0.0) c.pulse else Color.White)
        }
        if (i.trackDeg != null) drawPath(Path().apply {
            moveTo(cx, cy - 146f * k); lineTo(cx + 11f * k, cy - 128f * k); lineTo(cx - 11f * k, cy - 128f * k); close()
        }, Color.White)
        if (wind != null) drawPath(tri(wind.fromDeg, 94f, 128f, 9.0), WindYellow)
        fun marker(brg: Double, letter: String, color: Color) {
            val p = pt(136f, brg)
            drawCircle(color, 13f * k, p)
            label(m, letter, p, 16f * k, Ink)
        }
        i.goalBrg?.let { marker(it, "G", c.sky) }
        i.takeoffBrg?.let { marker(it, "T", TakeoffTeal) }
        // The climb in the middle.
        val num = Color.White
        if (!small) label(m, kind, Offset(cx, cy - 36f * k), 19f * k, num.copy(alpha = 0.85f), FontWeight.Bold)
        label(m, climbText, Offset(cx, cy + (if (small) 0f else 6f) * k), (if (small) 58f else 62f) * k, num, spacingEm = -0.03f)
        if (!small) label(m, avgText, Offset(cx, cy + 50f * k), 16f * k, num.copy(alpha = 0.85f), FontWeight.Bold)
        // The corners of the tile: wind on the left, the track in degrees on the right.
        if (!small) { // a small ring has no room beside it
            val pad = 14.dp.toPx()
            val big = min(26f * k, 30.sp.toPx())
            val sub = min(14f * k, 16.sp.toPx())
            if (windText != null && windSide != null) {
                label(m, windText, Offset(pad, pad + big * 0.55f), big, WindYellow, anchor = Anchor.START)
                label(m, "$speedUnit $windSide", Offset(pad, pad + big * 1.25f + sub * 0.3f), sub, WindYellow, FontWeight.Bold, Anchor.START)
            }
            if (heading != null) {
                label(m, heading, Offset(size.width - pad, pad + big * 0.55f), big, Color.White, anchor = Anchor.END)
                label(m, tr("track"), Offset(size.width - pad, pad + big * 1.25f + sub * 0.3f), sub, Color.White.copy(alpha = 0.66f), FontWeight.Bold, Anchor.END)
            }
        }
    }
}

// ---------- the speed dial ----------

@Composable
private fun SpeedDial(i: BoxInputs, slow: Boolean) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val m = rememberTextMeasurer()
    val gsKmh = i.speedMs * 3.6
    val airKmh = i.airspeedMs?.times(3.6)
    val gsText = if (i.hasFix) u.speed(i.speedMs.toDouble()) else "—"
    val unitLine = tr("{0} ground", u.speed)
    val bottom = when {
        airKmh == null -> tr("Airspeed after a few turns")
        slow -> tr("SLOW · air {0} est.", u.speed(airKmh / 3.6))
        i.stfKmh != null -> tr("Fly {0} · air {1}", u.speed(i.stfKmh / 3.6), u.speed(airKmh / 3.6))
        else -> tr("Air {0} est.", u.speed(airKmh / 3.6))
    }
    val maxText = u.speed(DialMaths.MAX_KMH / 3.6)
    val text = Color.White
    val muted = if (slow) Color.White else Color.White.copy(alpha = 0.66f)
    val windCol = if (slow) Color.White else WindYellow
    val stfCol = if (slow) Color.White else TakeoffTeal
    val litA = c.sky
    val litB = TakeoffTeal
    Canvas(Modifier.fillMaxSize()) {
        val side = min(size.width, size.height)
        val k = side / 300f
        val cx = size.width / 2f
        val cy = size.height / 2f + 6f * k
        val small = side < 170.dp.toPx()
        fun pt(r: Float, deg: Double): Offset {
            val a = Math.toRadians(deg)
            return Offset(cx + r * k * sin(a).toFloat(), cy - r * k * cos(a).toFloat())
        }
        fun arc(color: Color, r: Float, from: Double, to: Double, width: Float, cap: StrokeCap = StrokeCap.Butt) {
            val a0 = minOf(from, to)
            val sweep = (maxOf(from, to) - a0).coerceAtLeast(0.5)
            drawArc(color, (a0 - 90.0).toFloat(), sweep.toFloat(), false, Offset(cx - r * k, cy - r * k), Size(2 * r * k, 2 * r * k),
                style = Stroke(width * k, cap = cap))
        }
        fun tri(kmh: Double, tipR: Float, baseR: Float, half: Double) = Path().apply {
            val a = DialMaths.angle(kmh)
            val t = pt(tipR, a); val l = pt(baseR, a - half); val r = pt(baseR, a + half)
            moveTo(t.x, t.y); lineTo(l.x, l.y); lineTo(r.x, r.y); close()
        }
        // The arc of blocks: ground speed lights them from the left.
        val n = DialMaths.SEGMENTS
        val step = 2 * DialMaths.HALF_SWEEP / n
        val on = if (i.hasFix) DialMaths.lit(gsKmh) else 0
        val off = Color.White.copy(alpha = if (slow) 0.22f else 0.1f)
        for (s in 0 until n) {
            val col = if (s < on) (if (slow) Color.White else lerp(litA, litB, s / (n - 1f))) else off
            arc(col, 112f, -DialMaths.HALF_SWEEP + s * step + 1.4, -DialMaths.HALF_SWEEP + (s + 1) * step - 1.4, 24f)
        }
        // The wing's own range: a band from trim to full bar, and a tick at trim.
        arc(if (slow) Color.White else Color.White.copy(alpha = 0.32f), 92f, DialMaths.angle(i.trimKmh), DialMaths.angle(i.fullBarKmh), 5f, StrokeCap.Round)
        drawLine(text, pt(97f, DialMaths.angle(i.trimKmh)), pt(127f, DialMaths.angle(i.trimKmh)), 3.5f * k, StrokeCap.Round)
        if (airKmh != null) {
            // The wind's share: the gap between speed over the ground and speed through the air.
            arc(windCol, 145f, DialMaths.angle(gsKmh), DialMaths.angle(airKmh), 4f, StrokeCap.Round)
            i.stfKmh?.let { stf ->
                val p = pt(92f, DialMaths.angle(stf))
                drawPath(Path().apply {
                    moveTo(p.x, p.y - 8f * k); lineTo(p.x + 6.5f * k, p.y); lineTo(p.x, p.y + 8f * k); lineTo(p.x - 6.5f * k, p.y); close()
                }, stfCol, style = Stroke(2.8f * k, join = StrokeJoin.Round))
            }
        }
        if (i.hasFix) drawPath(tri(gsKmh, 127f, 143f, 4.5), text)
        if (airKmh != null) drawPath(tri(airKmh, 129f, 145f, 5.5), windCol, style = Stroke(3f * k, join = StrokeJoin.Round))
        if (!small) {
            label(m, "0", pt(140f, DialMaths.angle(0.0)), 20f * k, muted, FontWeight.Bold)
            label(m, maxText, pt(140f, DialMaths.angle(DialMaths.MAX_KMH)), 20f * k, muted, FontWeight.Bold)
        }
        label(m, gsText, Offset(cx, cy - 8f * k), (if (gsText.length > 2) 78f else 92f) * k, text, spacingEm = -0.03f)
        if (!small) {
            label(m, unitLine, Offset(cx, cy + 50f * k), 21f * k, muted, FontWeight.Bold)
            label(m, bottom, Offset(cx, cy + 108f * k), min(25f * k, size.width / (bottom.length * 0.56f)), text)
        }
    }
}
