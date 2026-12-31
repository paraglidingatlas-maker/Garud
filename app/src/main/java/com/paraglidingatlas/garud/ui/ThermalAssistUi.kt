package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.AssistFix
import com.paraglidingatlas.garud.data.AssistView
import com.paraglidingatlas.garud.data.ThermalAssist
import com.paraglidingatlas.garud.data.Wind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import com.paraglidingatlas.garud.l10n.tr

// Wave 6, 6.2: the thermal assistant on the Thermal page. Rule 5: it shows where the lift was, nothing more.

/**
 * The assistant's drawing for the latest fixes, worked out off the main thread at most every 2 fixes, and only
 * while [active]. Null until there is enough to draw.
 */
@Composable
internal fun rememberAssistView(fixes: List<AssistFix>, wind: Wind?, hasBarometer: Boolean, active: Boolean): AssistView? {
    var view by remember { mutableStateOf<AssistView?>(null) }
    val tick = fixes.size / 2 + (fixes.lastOrNull()?.t ?: 0L) / 2000
    LaunchedEffect(active, tick) {
        if (!active) { view = null; return@LaunchedEffect }
        val copy = fixes.toList()
        view = withContext(Dispatchers.Default) { ThermalAssist.view(copy, wind?.east, wind?.north, hasBarometer) }
    }
    return view
}

/**
 * The Thermal page's hero in assistant mode: the climb number and 30 s average stay at the top, never covered,
 * the drawing takes the room the vario ring had, and the core line sits under it.
 */
@Composable
internal fun ThermalAssistHero(climbText: String, avgText: String, unit: String, label: String, view: AssistView?,
    trackDeg: Float?, northUp: Boolean) {
    val u = LocalUnits.current
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                fontFamily = InterTight, modifier = Modifier.weight(1f))
            Text(unit, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(climbText, color = Color.White, fontSize = 76.sp, lineHeight = 76.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = InterTight, letterSpacing = (-3).sp, maxLines = 1)
            Text("  30 s  $avgText", color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                fontFamily = InterTight, maxLines = 1, modifier = Modifier.padding(bottom = 10.dp))
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(AssistPanel)) { // review fix (screenshots): dark, so the strongest-lift green stands out on the green tile
            AssistDrawing(view, trackDeg, northUp, Modifier.fillMaxSize().padding(8.dp))
            Text(if (northUp || trackDeg == null) tr("North up") else tr("Track up"), color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
            if (view != null && !view.driftCorrected) Text(tr("No wind yet"), color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        Text(
            if (view == null) tr("Thermal assistant: circling needed") else ThermalAssist.coreLine(view) { u.height(it) },
            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** The recent circles seen from above, each fix coloured by its climb, the glider in the middle, the core marked. */
@Composable
internal fun AssistDrawing(view: AssistView?, trackDeg: Float?, northUp: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val cx = size.width / 2
        val cy = size.height / 2
        val half = size.minDimension / 2 - 10.dp.toPx()
        if (half <= 0f) return@Canvas
        val track = trackDeg?.toDouble()
        val pts = view?.points.orEmpty()
        var maxR = 60.0
        for (p in pts) maxR = maxOf(maxR, hypot(p.x, p.y))
        val core = view?.let { v -> v.coreX?.let { x -> v.coreY?.let { y -> x to y } } }
        core?.let { maxR = maxOf(maxR, hypot(it.first, it.second) + 15) }
        val k = half / maxR
        fun at(x: Double, y: Double): Offset {
            val (sx, sy) = ThermalAssist.toScreen(x, y, track, northUp)
            return Offset(cx + (sx * k).toFloat(), cy - (sy * k).toFloat())
        }
        // A 50 m ring for scale.
        drawCircle(Color.White.copy(alpha = 0.14f), (50 * k).toFloat(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
        drawNorth(at(0.0, maxR * 0.98).let { Offset(it.x - cx, it.y - cy) }, Offset(cx, cy))
        if (pts.size >= 2) {
            val line = Path()
            pts.forEachIndexed { i, p -> val o = at(p.x, p.y); if (i == 0) line.moveTo(o.x, o.y) else line.lineTo(o.x, o.y) }
            drawPath(line, Color.White.copy(alpha = 0.3f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        val n = pts.size
        pts.forEachIndexed { i, p ->
            val age = if (n <= 1) 1f else i / (n - 1f)
            val r = (3.dp.toPx() + 3.dp.toPx() * age)
            drawCircle(climbColor(p.climb).copy(alpha = 0.55f + 0.45f * age), r, at(p.x, p.y))
        }
        core?.let { (x, y) ->
            val o = at(x, y)
            drawLine(Color.White.copy(alpha = 0.8f), Offset(cx, cy), o, 2.5.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            drawCircle(Color.White, 13.dp.toPx(), o, style = Stroke(3.dp.toPx()))
            drawCircle(Color.White, 3.5.dp.toPx(), o)
        }
        // The glider, pointing the way it flies.
        val heading = if (northUp || track == null) (track ?: 0.0).toFloat() else 0f
        rotate(heading, Offset(cx, cy)) { drawGlider(Offset(cx, cy)) }
    }
}

private fun DrawScope.drawGlider(at: Offset) {
    val p = Path().apply {
        moveTo(at.x, at.y - 11.dp.toPx())
        lineTo(at.x + 8.dp.toPx(), at.y + 8.dp.toPx())
        lineTo(at.x, at.y + 4.dp.toPx())
        lineTo(at.x - 8.dp.toPx(), at.y + 8.dp.toPx())
        close()
    }
    drawPath(p, Color(0xFFFFC53D))
    drawPath(p, Color.Black.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx()))
}

/** A small north mark at [dir] from the centre [c]. */
private fun DrawScope.drawNorth(dir: Offset, c: Offset) {
    val len = hypot(dir.x, dir.y)
    if (len < 1f) return
    val ux = dir.x / len; val uy = dir.y / len
    val tip = Offset(c.x + ux * len, c.y + uy * len)
    val base = Offset(c.x + ux * (len - 12.dp.toPx()), c.y + uy * (len - 12.dp.toPx()))
    val w = 6.dp.toPx()
    val p = Path().apply {
        moveTo(tip.x, tip.y); lineTo(base.x - uy * w, base.y + ux * w); lineTo(base.x + uy * w, base.y - ux * w); close()
    }
    drawPath(p, Color.White.copy(alpha = 0.75f))
}

/** Review fix (screenshots): the assistant's panel, near-black whatever the tile colour, so every climb colour shows. */
private val AssistPanel = Color(0xEB111418)
