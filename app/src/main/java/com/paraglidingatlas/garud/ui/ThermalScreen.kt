package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Circles
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.ThermalAnalysis
import com.paraglidingatlas.garud.data.ThermalCircle
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.compass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import com.paraglidingatlas.garud.l10n.tr

/** One thermal of a flight: its circles with the wind drift taken out, where the climb was strongest, step by step. */
@Composable
fun ThermalScreen(id: String, index: Int, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val context = LocalContext.current
    var flight by remember { mutableStateOf<Flight?>(null) }
    var thermals by remember { mutableStateOf<List<ThermalAnalysis>>(emptyList()) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val loaded = withContext(Dispatchers.IO) {
            FlightStore.load(context, id)?.takeIf { it.samples.isNotEmpty() }?.let { it to Circles.of(it) }
        }
        if (loaded == null) missing = true else { thermals = loaded.second; flight = loaded.first }
    }
    ThermalContent(flight, thermals, missing, index, onBack, onOpen)
}

/** The layout, apart from loading, so it can be checked without a phone. */
@Composable
fun ThermalContent(
    flight: Flight?, thermals: List<ThermalAnalysis>, missing: Boolean, index: Int, onBack: () -> Unit, onOpen: (Int) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val a = thermals.getOrNull(index)
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (a != null) tr("Thermal {0} of {1}", index + 1, thermals.size) else tr("Debrief"), tr("Thermal"), onBack)
        Spacer(Modifier.height(2.dp))
        val f = flight
        if (missing || (f != null && a == null)) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This thermal could not be opened."), c.tx) }
            WidePill(tr("Back to debrief"), onBack, strong = true)
            return@Column
        }
        if (f == null || a == null) { Body(tr("Loading…"), c.mu); return@Column }

        var pick by rememberSaveable(index) { mutableIntStateOf(0) }
        val circle = a.circles.getOrNull(pick)

        // The thermal at a glance.
        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column {
                Kicker(tr("Started {0} · {1} into the flight", clockTime(a.startMs), elapsedText((a.startMs - f.samples.first().t) / 1000)), Color(0xFF9BA3AF))
                ValueUnit(signedHeight(u, a.gainM).substringBeforeLast(' '), u.alt, 52.sp, Color.White, Color(0xFF9BA3AF))
                Spacer(Modifier.height(12.dp))
                Row {
                    HeroFigure(tr("Average climb"), u.climb(a.avgClimb.toFloat()), u.climb, c.lime, Modifier.weight(1.2f))
                    HeroFigure(tr("Time"), minSec(a.durationS), "", Color.White, Modifier.weight(1f))
                    HeroFigure(tr("Circles"), "${a.circles.size}", "", c.sky, Modifier.weight(0.9f))
                }
            }
        }

        // How well centred.
        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(a.score, 84.dp, c.ok, c.ok.copy(alpha = 0.18f), c.tx)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(Circles.scoreWord(a.score), color = c.tx, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    Body(Circles.shiftText(a) { u.height(it) }, c.tx, 15.sp, FontWeight.SemiBold)
                    val w = Wind(a.windEast, a.windNorth, 0)
                    Kicker(
                        if (w.speed < 0.5) tr("No wind drift to take out")
                        else tr("Wind drift taken out: {0} {1} from {2}", u.speed(w.speed), u.speed, compass(w.fromDeg)),
                        c.softTx
                    )
                }
            }
        }
        if (a.circles.isNotEmpty()) Body(tr("The score and the strong side come from how the climb rose and fell round each circle. How far off the core was is a rough figure."), c.mu, 13.sp)

        // The circles from above.
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (circle != null) tr("Circle {0} of {1}", pick + 1, a.circles.size) else tr("From above"), color = c.tx, fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Kicker(tr("drifting with the wind"))
                }
                CirclePlan(a, circle, Modifier.fillMaxWidth().aspectRatio(1f))
                ClimbLegend(Modifier.fillMaxWidth())
                if (circle != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(c.orange))
                    Spacer(Modifier.width(6.dp))
                    Kicker(tr("Likely core (rough)"), c.mu)
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(c.tx))
                    Spacer(Modifier.width(6.dp))
                    Kicker(tr("Centre of the circle"), c.mu)
                }
            }
        }

        if (circle != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StepButton(tr("‹ Circle"), pick > 0, Modifier.weight(1f)) { pick-- }
                StepButton(tr("Circle ›"), pick < a.circles.lastIndex, Modifier.weight(1f)) { pick++ }
            }
            CircleFacts(circle)
            BTile(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Climb per circle"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                        val vs = a.circles.map { it.avgClimb }
                        Kicker("${u.climb(vs.min().toFloat())} to ${u.climb(vs.max().toFloat())} ${u.climb}")
                    }
                    CircleClimbBars(a.circles.map { it.avgClimb }, pick, { pick = it }, Modifier.fillMaxWidth().height(84.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Kicker(tr("First"), modifier = Modifier.weight(1f))
                        Kicker(tr("Tap a bar to see that circle"))
                        Spacer(Modifier.weight(1f))
                        Kicker(tr("Last"))
                    }
                }
            }
        } else {
            BTile(Modifier.fillMaxWidth()) {
                Body(tr("This climb was shorter than one full turn, so there are no circles to step through."), c.tx, 15.sp)
            }
        }

        // Where it was.
        val (path, cols) = remember(f, a) {
            val part = f.samples.subList(a.from, a.to + 1)
            part.map { doubleArrayOf(it.lat, it.lon) } to part.map { climbColor(it.vario.toDouble()).toArgb() }
        }
        val core = remember(a, circle) {
            if (a.coreX == null || a.coreY == null) null
            else Circles.toLatLon(a, a.coreX!!, a.coreY!!, circle?.let { (it.startMs + it.endMs) / 2 } ?: ((a.startMs + a.endMs) / 2))
        }
        val mid = f.samples[(a.from + a.to) / 2]
        val zoom = remember(f, a) { mapZoom(f.samples.subList(a.from, a.to + 1)) }
        BTile(Modifier.fillMaxWidth().height(260.dp), pad = 0.dp) {
            FlightMap(
                MapMarks(path = path, pathColors = cols, places = listOfNotNull(core?.let { Place(tr("Core"), it.first, it.second, 0.0) })),
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)), follow = false, zoom = zoom,
                centre = GeoPoint(mid.lat, mid.lon)
            )
        }
        Body(tr("On the map: the track over the ground, as flown") + (if (core != null) tr(", and the core where it was half-way through the circle.") else "."), c.mu, 13.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton(tr("‹ Thermal"), index > 0, Modifier.weight(1f)) { onOpen(index - 1) }
            StepButton(tr("Thermal ›"), index < thermals.lastIndex, Modifier.weight(1f)) { onOpen(index + 1) }
        }
        WidePill(tr("Back to debrief"), onBack)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeroFigure(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Kicker(label, Color(0xFF9BA3AF))
        ValueUnit(value, unit, 26.sp, color, Color(0xFF9BA3AF))
    }
}

/** The selected circle in numbers, with its sectors as a small rose. */
@Composable
private fun CircleFacts(k: ThermalCircle) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact(tr("Average climb"), "${u.climb(k.avgClimb.toFloat())} ${u.climb}", climbColor(k.avgClimb))
                Fact(tr("Stronger side"), "${compass(k.liftDeg)} · ±${u.climb(k.amp.toFloat()).removePrefix("+")} ${u.climb}", c.tx)
                Fact(tr("Radius"), u.height(k.radiusM), c.tx)
                Fact(tr("Off the core, roughly"), u.height(k.roughOffsetM), c.tx)
                Fact(tr("Turning"), if (k.clockwise) tr("Right") else tr("Left"), c.tx)
            }
            Spacer(Modifier.width(10.dp))
            SectorRose(k, Modifier.size(132.dp))
        }
    }
}

@Composable
private fun Fact(label: String, value: String, color: Color) {
    Column {
        Kicker(label)
        Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    }
}

/** Eight wedges round the circle's centre, each coloured by its average climb; the one on the fitted stronger side outlined. */
@Composable
private fun SectorRose(k: ThermalCircle, modifier: Modifier) {
    val c = LocalBento.current
    val tm = rememberTextMeasurer()
    val label = TextStyle(color = c.mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    Canvas(modifier.semantics { contentDescription = tr("Climb on each side of the circle") }) {
        val pad = 14.dp.toPx()
        val r = size.minDimension / 2 - pad
        val o = Offset(size.width / 2, size.height / 2)
        for (s in 0 until 8) {
            val v = k.sectorClimb[s]
            val start = -90f + s * 45f - 22.5f
            drawArc(if (v == null) c.ln else climbColor(v), start + 1.5f, 42f, true,
                topLeft = Offset(o.x - r, o.y - r), size = androidx.compose.ui.geometry.Size(2 * r, 2 * r))
        }
        val b = Circles.sectorOf(kotlin.math.sin(Math.toRadians(k.liftDeg)), kotlin.math.cos(Math.toRadians(k.liftDeg)))
        drawArc(c.tx, -90f + b * 45f - 22.5f + 1.5f, 42f, true, topLeft = Offset(o.x - r, o.y - r),
            size = androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(2.5.dp.toPx()))
        drawCircle(c.tile, r * 0.32f, o)
        val n = tm.measure("N", label)
        drawText(n, topLeft = Offset(o.x - n.size.width / 2f, 0f))
    }
}

/**
 * The thermal from above in the frame that drifts with the wind: every circle faint, the picked one coloured
 * by climb with its fitted circle and centre, and the likely core. Scaled to the picked circle and the core.
 */
@Composable
private fun CirclePlan(a: ThermalAnalysis, k: ThermalCircle?, modifier: Modifier) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val tm = rememberTextMeasurer()
    val label = TextStyle(color = c.mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(c.bg).semantics { contentDescription = tr("The circles of the thermal seen from above") }) {
        // What to fit: the picked circle and the core, else the whole thermal.
        val from = k?.let { it.from - a.from } ?: 0
        val to = k?.let { it.to - a.from } ?: a.xs.lastIndex
        var x0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
        fun take(x: Double, y: Double) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        for (i in from..to) take(a.xs[i], a.ys[i])
        if (a.coreX != null && a.coreY != null) take(a.coreX!!, a.coreY!!)
        val span = maxOf(x1 - x0, y1 - y0, 30.0) * 1.35
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        val scale = (size.minDimension / span).toFloat()
        fun p(x: Double, y: Double) = Offset(size.width / 2 + ((x - cx) * scale).toFloat(), size.height / 2 - ((y - cy) * scale).toFloat())

        // Every fix of the thermal, faint.
        val all = Path()
        for (i in a.xs.indices) { val q = p(a.xs[i], a.ys[i]); if (i == 0) all.moveTo(q.x, q.y) else all.lineTo(q.x, q.y) }
        drawPath(all, c.mu.copy(alpha = 0.28f), style = Stroke(1.5.dp.toPx()))

        // The picked circle (or the whole thermal), coloured by climb.
        val outline = Path()
        for (i in from..to) { val q = p(a.xs[i], a.ys[i]); if (i == from) outline.moveTo(q.x, q.y) else outline.lineTo(q.x, q.y) }
        drawPath(outline, c.tile, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
        for (i in from + 1..to) drawLine(climbColor(a.climbs[i]), p(a.xs[i - 1], a.ys[i - 1]), p(a.xs[i], a.ys[i]), 5.dp.toPx(), StrokeCap.Round)

        // Fitted circle and its centre.
        if (k != null) {
            val o = p(k.cx, k.cy)
            drawCircle(c.tx.copy(alpha = 0.45f), (k.radiusM * scale).toFloat(), o,
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))))
            drawCircle(c.tx, 4.5.dp.toPx(), o)
            if (a.coreX != null && a.coreY != null) drawLine(c.orange, o, p(a.coreX!!, a.coreY!!), 2.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        }
        // The likely core.
        if (a.coreX != null && a.coreY != null) {
            val q = p(a.coreX!!, a.coreY!!)
            drawCircle(Color.White, 11.dp.toPx(), q)
            drawCircle(c.orange, 8.dp.toPx(), q)
            drawCircle(Color.White, 3.dp.toPx(), q)
        }

        northAndScale(this, tm, label, scale, u)
    }
}

private fun northAndScale(d: DrawScope, tm: androidx.compose.ui.text.TextMeasurer, style: TextStyle, scale: Float, u: Units) = with(d) {
    // North arrow, top right.
    val nx = size.width - 22.dp.toPx(); val ny = 16.dp.toPx()
    val arrow = Path().apply {
        moveTo(nx, ny); lineTo(nx + 6.dp.toPx(), ny + 16.dp.toPx()); lineTo(nx, ny + 12.dp.toPx()); lineTo(nx - 6.dp.toPx(), ny + 16.dp.toPx()); close()
    }
    drawPath(arrow, style.color)
    val n = tm.measure("N", style)
    drawText(n, topLeft = Offset(nx - n.size.width / 2f, ny + 18.dp.toPx()))
    // Scale bar, bottom left: a round length about a quarter of the width.
    val target = size.width / 4 / scale
    val steps = if (u.altUnit == com.paraglidingatlas.garud.data.AltUnit.FT) listOf(25, 50, 100, 200, 500, 1000).map { it / Units.FT_PER_M to "$it ft" }
        else listOf(10, 20, 25, 50, 100, 200, 500).map { it.toDouble() to "$it m" }
    val (len, text) = steps.lastOrNull { it.first <= target } ?: steps.first()
    val x = 14.dp.toPx(); val y = size.height - 14.dp.toPx()
    val w = (len * scale).toFloat()
    drawLine(style.color, Offset(x, y), Offset(x + w, y), 2.5.dp.toPx(), StrokeCap.Round)
    drawLine(style.color, Offset(x, y - 5.dp.toPx()), Offset(x, y), 2.dp.toPx())
    drawLine(style.color, Offset(x + w, y - 5.dp.toPx()), Offset(x + w, y), 2.dp.toPx())
    val t = tm.measure(text, style)
    drawText(t, topLeft = Offset(x, y - 8.dp.toPx() - t.size.height))
}

@Composable
private fun StepButton(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (enabled) c.orange else c.tile)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color.White else c.mu.copy(alpha = 0.6f), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
    }
}

/** "57:48", or "1:05:10" from an hour on. */
private fun elapsedText(s: Long): String =
    if (s >= 3600) "${s / 3600}:${String.format(java.util.Locale.US, "%02d", (s % 3600) / 60)}:${String.format(java.util.Locale.US, "%02d", s % 60)}"
    else minSec(s)

/** A zoom that fits the thermal's ground track on a phone-width map (zoom 12 to 17). */
private fun mapZoom(part: List<com.paraglidingatlas.garud.data.Sample>): Double {
    if (part.isEmpty()) return 16.0
    val lat = part.map { it.lat }; val lon = part.map { it.lon }
    val extent = maxOf(
        com.paraglidingatlas.garud.data.Stats.haversine(lat.min(), lon.min(), lat.max(), lon.min()),
        com.paraglidingatlas.garud.data.Stats.haversine(lat.min(), lon.min(), lat.min(), lon.max()),
        80.0
    )
    val metresPerDpAtZoom0 = 156_543.0 * kotlin.math.cos(Math.toRadians(lat.average()))
    val z = kotlin.math.ln(metresPerDpAtZoom0 * 340 / (extent * 1.4)) / kotlin.math.ln(2.0)
    return z.coerceIn(12.0, 17.0)
}
