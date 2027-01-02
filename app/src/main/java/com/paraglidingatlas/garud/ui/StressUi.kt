package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Stress
import com.paraglidingatlas.garud.data.StressResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.util.Calendar
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * What the debrief knows about the pilot's body on this flight: stress from pulse, and the
 * (rated, measured) stress of earlier rated real flights, newest first, for the matching count.
 */
class FlightBody(val stress: StressResult?, val pastRatings: List<Pair<Int, Int>>, val skipped: Boolean)

/** Marks a flight whose "How did it feel?" card was skipped. Kept in the flight's folder. */
const val RATING_SKIPPED_FILE = "rating-skipped"

/** How many earlier real flights give the baseline and the matching count. */
private const val PAST_FLIGHTS = 10

private fun analyse(f: Flight, past: List<List<Int>>): StressResult? {
    val p = Settings.state.value
    return Stress.analyse(f, p.restingHr, p.maxHr, p.birthYear, Calendar.getInstance().get(Calendar.YEAR), past)
}

/** Reads the earlier flights and works out the stress. Slow: call off the main thread. */
fun loadFlightBody(context: Context, flight: Flight): FlightBody {
    val id = flight.summary.id
    val sample = DemoFlights.isDemo(id)
    // Sample and simulated pulses are invented, so they are never compared with real flights.
    val earlier = if (sample) emptyList() else FlightStore.list(context)
        .filter { !DemoFlights.isDemo(it.id) && it.id != id && it.startMs < flight.summary.startMs }
        .take(PAST_FLIGHTS)
        .mapNotNull { FlightStore.load(context, it.id) }
    val pulses = earlier.map { f -> f.samples.mapNotNull { it.hr } }
    val ratings = earlier.mapNotNull { f ->
        val r = f.notes.rating ?: return@mapNotNull null
        analyse(f, pulses)?.let { r.stress to it.measured }
    }
    return FlightBody(analyse(flight, pulses), ratings, FlightStore.file(context, id, RATING_SKIPPED_FILE).exists())
}

/** Loads [FlightBody] once per flight; in screenshots it uses this flight alone. Null while loading. */
@Composable
fun rememberFlightBody(flight: Flight): FlightBody? {
    if (LocalInspectionMode.current) return remember(flight) { FlightBody(analyse(flight, emptyList()), emptyList(), false) }
    val context = LocalContext.current
    var body by remember(flight) { mutableStateOf<FlightBody?>(null) }
    // G1 review: a flight whose earlier flights cannot be read still finishes loading, with no pulse to compare.
    LaunchedEffect(flight) {
        body = withContext(Dispatchers.IO) { runCatching { loadFlightBody(context, flight) }.getOrElse { FlightBody(null, emptyList(), false) } }
    }
    return body
}

private val Calm = Color(0xFF2B8FD6)
private val Mid = Color(0xFF9B51E0)
private val Tense = Color(0xFFE5484D)

/** Calm (blue) through violet to tense (red), for an index 0 to 1. Saturated all the way, so white text reads on it. */
fun stressColor(v: Double): Color {
    val x = v.coerceIn(0.0, 1.0).toFloat()
    // Wave 8, 8.7: blue through grey to orange for red-green colour blindness.
    if (SafeColours.on) return if (x < 0.5f) lerp(SafeColours.Lift, SafeColours.Mid, x / 0.5f) else lerp(SafeColours.Mid, SafeColours.Sink, (x - 0.5f) / 0.5f)
    return if (x < 0.5f) lerp(Calm, Mid, x / 0.5f) else lerp(Mid, Tense, (x - 0.5f) / 0.5f)
}

/** Fills the gaps of [index] with the nearest value before, so a track keeps one colour through a dropout. */
private fun filled(index: List<Double?>): List<Double?> {
    var last: Double? = index.firstOrNull { it != null }
    return index.map { v -> if (v != null) { last = v; v } else last }
}

@Composable
fun StressLegend(modifier: Modifier = Modifier) {
    val c = LocalBento.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Kicker(tr("Calm"), c.mu)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
            .background(Brush.horizontalGradient(listOf(Calm, Mid, Tense))))
        Spacer(Modifier.width(8.dp))
        Kicker(tr("Tense"), c.mu)
    }
}

/**
 * The debrief's altitude line, coloured by stress from pulse when there is any; otherwise the plain
 * sky-blue chart. Same marks as [BentoChart].
 */
@Composable
fun StressAltitudeChart(alt: List<Float>, body: FlightBody?, marks: List<Float>, description: String = tr("Altitude through the flight")) {
    val index = body?.stress?.index
    if (index == null) { BentoChart(alt, LocalBento.current.sky, description, marks); return }
    StressLineChart(alt, filled(index), description, marks)
    StressLegend(Modifier.fillMaxWidth().padding(top = 6.dp))
}

/** A line chart whose colour follows [index] point by point. */
@Composable
fun StressLineChart(
    values: List<Float?>, index: List<Double?>, description: String,
    marks: List<Float> = emptyList(), height: Dp = 110.dp, markLabels: List<String>? = null
) {
    val c = LocalBento.current
    val step = (values.size / 600).coerceAtLeast(1)
    val pts = remember(values) { values.filterIndexed { i, _ -> i % step == 0 } }
    val cols = remember(index, step) { index.filterIndexed { i, _ -> i % step == 0 } }
    val present = pts.filterNotNull()
    if (present.size < 2) return
    val lo = present.min()
    val span = (present.max() - lo).takeIf { it > 0.001f } ?: 1f
    Box(Modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxWidth().height(height).padding(top = 18.dp).semantics { contentDescription = description }) {
            drawLine(c.ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            for (m in marks) {
                val x = size.width * m.coerceIn(0f, 1f)
                drawLine(c.mu.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx(), StrokeCap.Round)
            }
            fun xy(i: Int, v: Float) = Offset(size.width * i / (pts.size - 1).coerceAtLeast(1), size.height - (v - lo) / span * size.height * 0.92f)
            // A light fill under the line, then the line in segments, each in its own colour.
            val fill = Path()
            var open = false
            var firstX = 0f
            var lastX = 0f
            pts.forEachIndexed { i, v ->
                if (v == null) {
                    if (open) { fill.lineTo(lastX, size.height); fill.lineTo(firstX, size.height); fill.close() }
                    open = false
                } else {
                    val p = xy(i, v)
                    if (open) fill.lineTo(p.x, p.y) else { fill.moveTo(p.x, size.height); fill.lineTo(p.x, p.y); firstX = p.x }
                    lastX = p.x
                    open = true
                }
            }
            if (open) { fill.lineTo(lastX, size.height); fill.lineTo(firstX, size.height); fill.close() }
            drawPath(fill, c.mu.copy(alpha = 0.10f))
            val w = 3.dp.toPx()
            for (i in 1 until pts.size) {
                val a = pts[i - 1] ?: continue
                val b = pts[i] ?: continue
                val col = cols.getOrNull(i)?.let { stressColor(it) } ?: c.mu
                drawLine(col, xy(i - 1, a), xy(i, b), w, StrokeCap.Round)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
            marks.forEachIndexed { n, m ->
                val x = (maxWidth * m.coerceIn(0f, 1f)) - 9.dp
                Box(
                    Modifier.padding(start = x.coerceIn(0.dp, maxWidth - 18.dp)).size(18.dp).clip(CircleShape).background(c.tx),
                    contentAlignment = Alignment.Center
                ) { Text(markLabels?.getOrNull(n) ?: "${n + 1}", color = c.bg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
            }
        }
    }
}

/** The track and its stress colours, thinned to at most about 1 500 points for the map. */
fun stressPath(flight: Flight, stress: StressResult?): Pair<List<DoubleArray>, List<Int>?> {
    val s = flight.samples
    val step = (s.size / 1500) + 1
    val keep = s.indices.filter { it % step == 0 }
    val path = keep.map { doubleArrayOf(s[it].lat, s[it].lon) }
    val cols = stress?.let { r -> val f = filled(r.index); keep.map { i -> (f[i]?.let { stressColor(it) } ?: Calm).toArgb() } }
    return path to cols
}

/** The debrief's stress map and its tensest moments. One call from the debrief. */
@Composable
fun StressSection(flight: Flight, body: FlightBody?, onMoment: (Long) -> Unit) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val s = flight.samples
    val stress = body?.stress

    // The map, coloured by stress from pulse.
    val (path, cols) = remember(flight, stress) { stressPath(flight, stress) }
    // Step 10: where the flight's photos were taken.
    val photoMarks = PhotoMarks.state.collectAsStateWithLifecycle().value?.takeIf { it.first == flight.summary.id }?.second.orEmpty()
    if (path.size >= 2) {
        BTile(Modifier.fillMaxWidth(), pad = 0.dp) {
            Column {
                // Step 29: the new map engine is proved here first; the old map is one tap away and the fallback.
                val alts = remember(flight) { s.map { it.gpsAlt } }
                DebriefMap(
                    path, cols, photoMarks, alts, zoomFor(path), centreOf(path),
                    Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                )
                Column(Modifier.padding(14.dp)) {
                    Text(if (stress != null) tr("Where you tensed up") else tr("Track"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    if (stress != null) {
                        Spacer(Modifier.height(6.dp))
                        StressLegend(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    // The five tensest moments.
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kicker(tr("Tensest moments") + if (stress?.moments?.isNotEmpty() == true) tr(" · tap one to see it") else "", c.softTx)
            when {
                body == null -> Body(tr("Working it out…"), c.softTx, 14.sp)
                stress == null -> Body(tr("No pulse on this flight. Pair a strap to see where you tensed up."), c.tx, 15.sp, FontWeight.SemiBold)
                stress.moments.isEmpty() -> Body(tr("Your pulse stayed close to your calm level all flight."), c.tx, 15.sp, FontWeight.SemiBold)
                else -> stress.moments.forEachIndexed { n, m ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { onMoment(m.tMs) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(stressColor(m.level)), contentAlignment = Alignment.Center) {
                            Text("${n + 1}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("{0} bpm", m.hr), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                                Text(formatDuration(m.elapsedS), color = c.softTx, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                            }
                            Body("${m.phase.replaceFirstChar { it.uppercase() }} at ${u.alt(m.altM)} ${u.alt}", c.tx, 14.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("›", color = c.softTx, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (stress != null) {
                Kicker(tr("Confidence {0} · {1}", stress.confidence.label, Stress.baselineText(stress.baseline)), c.softTx)
                Body(
                    tr("Stress from pulse, against your calm pulse of {0} bpm and a top of {1} bpm. ", stress.baseline.bpm.roundToInt(), stress.maxHr) +
                        tr("Above 2 500 m about 1 bpm per 300 m is taken off for height (an estimate)."),
                    c.softTx, 12.sp
                )
            }
        }
    }
}

private fun centreOf(path: List<DoubleArray>): GeoPoint {
    val la = path.map { it[0] }
    val lo = path.map { it[1] }
    return GeoPoint((la.min() + la.max()) / 2, (lo.min() + lo.max()) / 2)
}

/** A zoom that fits the whole track in a phone-wide, 260 dp tall map, roughly. */
private fun zoomFor(path: List<DoubleArray>): Double {
    val lat = (path.maxOf { it[0] } - path.minOf { it[0] }).coerceAtLeast(1e-4) * 1.3
    val lon = (path.maxOf { it[1] } - path.minOf { it[1] }).coerceAtLeast(1e-4) * 1.3
    val z = minOf(kotlin.math.log2(500.0 / lon), kotlin.math.log2(360.0 / lat))
    return kotlin.math.floor(z).coerceIn(8.0, 16.0)
}
