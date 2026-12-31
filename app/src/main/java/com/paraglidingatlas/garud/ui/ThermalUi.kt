package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Circles
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.SplitPart
import com.paraglidingatlas.garud.data.ThermalAnalysis
import com.paraglidingatlas.garud.data.TimeSplit
import com.paraglidingatlas.garud.data.TimeSplitResult
import com.paraglidingatlas.garud.data.TimeSplitStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

// ---------- climb colours: sink red to strong lift green ----------

private val ClimbStops = listOf(
    -2.0 to Color(0xFFE8336B),
    -0.5 to Color(0xFFFF8A3D),
    0.5 to Color(0xFFF2C230),
    1.5 to Color(0xFF8CCB3F),
    3.0 to Color(0xFF0E9F7E)
)

/** The colour for a climb in m/s: red in sink, yellow around zero, green in strong lift. */
fun climbColor(v: Double): Color {
    // Wave 8, 8.7: orange in sink through grey to blue in lift for red-green colour blindness.
    if (SafeColours.on) {
        val x = ((v + 2.0) / 5.0).coerceIn(0.0, 1.0).toFloat()
        return if (x < 0.4f) lerp(SafeColours.Sink, SafeColours.Mid, x / 0.4f) else lerp(SafeColours.Mid, SafeColours.Lift, (x - 0.4f) / 0.6f)
    }
    if (v <= ClimbStops.first().first) return ClimbStops.first().second
    for (i in 1 until ClimbStops.size) {
        val (b, cb) = ClimbStops[i]
        val (a, ca) = ClimbStops[i - 1]
        if (v <= b) return lerp(ca, cb, ((v - a) / (b - a)).toFloat())
    }
    return ClimbStops.last().second
}

/** The colour bar under a climb-coloured drawing. */
@Composable
fun ClimbLegend(modifier: Modifier = Modifier) {
    val c = LocalBento.current
    val u = LocalUnits.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Kicker(tr("Sink"), c.mu)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
            .background(Brush.horizontalGradient(ClimbStops.map { it.second })))
        Spacer(Modifier.width(8.dp))
        Kicker(tr("Strong lift {0} {1}", u.climb(3f), u.climb), c.mu)
    }
}

/** Colours of the three parts of the time split. */
@Composable
fun splitColor(p: SplitPart): Color {
    val c = LocalBento.current
    return when (p) {
        SplitPart.CLIMBING -> c.ok
        SplitPart.GLIDING -> c.sky
        SplitPart.SEARCHING -> c.warn
    }
}

fun splitLabel(p: SplitPart) = when (p) {
    SplitPart.CLIMBING -> tr("Climbing")
    SplitPart.GLIDING -> tr("Gliding")
    SplitPart.SEARCHING -> tr("Searching")
}

/** "1 h 12" or "14 min". */
fun hoursMinutes(s: Long): String = if (s >= 3600) "${s / 3600} h ${String.format(Locale.US, "%02d", (s % 3600) / 60)}" else tr("{0} min", (s + 30) / 60)

/** Clock time of day, "11:42". */
fun clockTime(ms: Long): String = SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/** A signed height with its unit, "+420 m". */
fun signedHeight(u: Units, m: Double): String = (if (m >= 0) "+" else "−") + u.height(m)

// ---------- debrief section ----------

/**
 * What the flight was made of, for the debrief: the time split and the list of thermals. Worked out off the
 * main thread (the split is cached in the flight's folder); shown straight away in previews.
 */
@Composable
fun FlightMadeOfSection(f: Flight, onThermal: (Int) -> Unit) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    var split by remember(f) { mutableStateOf(if (preview) TimeSplit.of(f) else null) }
    var thermals by remember(f) { mutableStateOf(if (preview) Circles.of(f) else null) }
    LaunchedEffect(f) {
        if (preview) return@LaunchedEffect
        split = withContext(Dispatchers.IO) { TimeSplitStore.get(context, f) }
        thermals = withContext(Dispatchers.Default) { Circles.of(f) }
    }
    split?.let { TimeSplitTile(it) }
    thermals?.let { ThermalsTile(it, onThermal) }
}

@Composable
fun TimeSplitTile(r: TimeSplitResult) {
    val c = LocalBento.current
    val u = LocalUnits.current
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Time split"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(tr("Airtime {0}", hoursMinutes(r.totalS)))
            }
            if (r.totalS <= 0) { Body(tr("Too short to split."), c.mu, 14.sp); return@Column }
            SplitBar(listOf(r.climbS, r.glideS, r.searchS), Modifier.fillMaxWidth().height(22.dp))
            SplitPart.entries.forEach { p ->
                val detail = when (p) {
                    SplitPart.CLIMBING -> r.climbAvg?.let { "average ${u.climb(it.toFloat())} ${u.climb}" }
                    SplitPart.GLIDING -> listOfNotNull(
                        r.glideRatio?.let { "glide ${String.format(Locale.US, "%.1f", it)} : 1" },
                        r.glideSink?.let { "sink ${String.format(Locale.US, "%.1f", u.climbOf(it))} ${u.climb}" }
                    ).joinToString(" · ").ifEmpty { null }
                    SplitPart.SEARCHING -> r.searchAvg?.let { "average ${u.climb(it.toFloat())} ${u.climb}" }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(splitColor(p)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(splitLabel(p), color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        if (detail != null && r.seconds(p) > 0) Kicker(detail)
                    }
                    Text("${hoursMinutes(r.seconds(p))} · ${(r.share(p) * 100).roundToInt()}%", color = c.tx, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, fontFamily = InterTight)
                }
            }
            Kicker(tr("Searching: turning without gain, short turns and S-turns"), c.mu)
        }
    }
}

/** A rounded bar in the three split colours, widths in proportion to [seconds]. */
@Composable
fun SplitBar(seconds: List<Long>, modifier: Modifier) {
    val cols = SplitPart.entries.map { splitColor(it) }
    val track = LocalBento.current.ln
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).semantics { contentDescription = tr("Climbing, gliding and searching time") }) {
        val total = seconds.sum().toFloat()
        if (total <= 0f) { drawRect(track); return@Canvas }
        var x = 0f
        val gap = 2.dp.toPx()
        seconds.forEachIndexed { i, s ->
            val w = size.width * s / total
            if (w > 0f) drawRect(cols[i], Offset(x, 0f), Size((w - if (i < seconds.lastIndex) gap else 0f).coerceAtLeast(0f), size.height))
            x += w
        }
    }
}

@Composable
fun ThermalsTile(thermals: List<ThermalAnalysis>, onThermal: (Int) -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var all by rememberSaveable { mutableStateOf(false) }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Thermals"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(if (thermals.isEmpty()) tr("None found") else tr("{0} · tap one to see its circles", thermals.size))
            }
            if (thermals.isEmpty()) {
                Body(tr("No circling climbs found on this flight."), c.mu, 14.sp)
                return@Column
            }
            val shown = if (all || thermals.size <= SHOWN) thermals else thermals.take(SHOWN)
            shown.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { onThermal(a.index) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(climbColor(a.avgClimb)), contentAlignment = Alignment.Center) {
                        Text("${a.index + 1}", color = if (climbColor(a.avgClimb).luminance() > 0.35f) Color(0xFF121418) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${signedHeight(u, a.gainM)} · ${u.climb(a.avgClimb.toFloat())} ${u.climb}", color = c.tx, fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                            Text(clockTime(a.startMs), color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                        }
                        val n = a.circles.size
                        Kicker(
                            "${minSec(a.durationS)} · " + (if (n == 0) tr("under one turn") else trn(n, "{0} circle", "{0} circles", n)) +
                                (a.score?.let { tr(" · centring {0} of 100", it) } ?: "")
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("›", color = c.mu, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (thermals.size > SHOWN) Text(
                if (all) tr("Show fewer") else tr("Show all {0}", thermals.size), color = c.orange, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { all = !all }.padding(vertical = 8.dp, horizontal = 4.dp)
            )
            Kicker(tr("Centring 0 to 100: how even the climb was round your circles"), c.mu)
        }
    }
}

private const val SHOWN = 6

/** "4:05" minutes and seconds. */
fun minSec(s: Long): String = "${s / 60}:${String.format(Locale.US, "%02d", abs(s % 60))}"

/** Bars of the average climb of each circle; tap one to pick it. */
@Composable
fun CircleClimbBars(values: List<Double>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier) {
    val c = LocalBento.current
    val hi = remember(values) { maxOf(values.maxOrNull() ?: 0.0, 0.5) }
    val lo = remember(values) { minOf(values.minOrNull() ?: 0.0, 0.0) }
    Canvas(
        modifier.semantics { contentDescription = tr("Average climb of each circle") }
            .tapToPick(values.size, onPick)
    ) {
        val n = values.size
        if (n == 0) return@Canvas
        val span = (hi - lo).toFloat()
        val zeroY = size.height * (hi / (hi - lo)).toFloat()
        drawLine(c.ln, Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
        val gap = (size.width / n * 0.25f).coerceAtMost(6.dp.toPx())
        val bw = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val h = (abs(v).toFloat() / span * size.height).coerceAtLeast(3.dp.toPx())
            val top = if (v >= 0) zeroY - h else zeroY
            val col = climbColor(v).copy(alpha = if (i == selected) 1f else 0.45f)
            drawRoundRect(col, Offset(i * (bw + gap), top), Size(bw, h), CornerRadius(minOf(4.dp.toPx(), bw / 2)))
            if (i == selected) drawRoundRect(c.tx, Offset(i * (bw + gap), top), Size(bw, h), CornerRadius(minOf(4.dp.toPx(), bw / 2)),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

private fun Modifier.tapToPick(n: Int, onPick: (Int) -> Unit): Modifier = pointerInput(n, onPick) {
    detectTapGestures { p -> if (n > 0) onPick((p.x / size.width * n).toInt().coerceIn(0, n - 1)) }
}
