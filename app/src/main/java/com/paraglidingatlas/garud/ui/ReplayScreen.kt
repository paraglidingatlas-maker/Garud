package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Findings
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.ReplayClock
import com.paraglidingatlas.garud.data.ReplayStop
import com.paraglidingatlas.garud.data.ReplayTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the replay needs from a flight, worked out once. */
class ReplayData(val flight: Flight) {
    val samples = flight.samples
    val times = ReplayTrack.times(samples)
    val durationMs = times.lastOrNull() ?: 0L
    val stops: List<ReplayStop> = ReplayTrack.stops(samples, flight.events, Findings.of(flight))
    /** The track for the map, thinned to at most about 1 500 points, with each point's flight time. */
    private val keep = run { val step = samples.size / 1500 + 1; samples.indices.filter { it % step == 0 || it == samples.lastIndex } }
    val path: List<DoubleArray> = keep.map { doubleArrayOf(samples[it].lat, samples[it].lon) }
    val pathTimes = LongArray(keep.size) { times[keep[it]] }
    /** Altitude for the small chart, at most about 600 points. */
    val chart: List<Float> = run { val step = samples.size / 600 + 1; samples.filterIndexed { i, _ -> i % step == 0 }.map { it.gpsAlt.toFloat() } }
    val start: Long = stops.firstOrNull { it.label == "Take-off" }?.tMs ?: 0L
}

/** A3: the flight played back on the map, with altitude, climb and pulse. */
@Composable
fun ReplayScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var data by remember { mutableStateOf<ReplayData?>(null) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val d = withContext(Dispatchers.IO) { FlightStore.load(context, id)?.takeIf { it.samples.size >= 2 }?.let { ReplayData(it) } }
        if (d == null) missing = true else data = d
    }
    val d = data
    if (d == null) { ReplayContent(null, missing, 0L, false, ReplayClock.DEFAULT_SPEED, true, 0, onBack); return }

    val clock = remember(d) { ReplayClock(d.durationMs).also { it.seek(d.start, nowMs()) } }
    var pos by remember(d) { mutableLongStateOf(d.start) }
    var playing by remember(d) { mutableStateOf(false) }
    var speed by remember(d) { mutableIntStateOf(ReplayClock.DEFAULT_SPEED) }
    var follow by remember(d) { mutableStateOf(true) }
    var recentre by remember(d) { mutableIntStateOf(0) }

    // While playing: read the clock on each frame, but redraw at most 30 times a second.
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (isActive) {
            withFrameNanos { }
            val now = nowMs()
            if (now - last < ReplayClock.FRAME_MS) continue
            last = now
            pos = clock.position(now)
            if (clock.atEnd(now)) { clock.pause(now); playing = false }
        }
    }

    fun seek(t: Long) { clock.seek(t, nowMs()); pos = clock.position(nowMs()) }
    ReplayContent(
        d, false, pos, playing, speed, follow, recentre, onBack,
        onPlay = { clock.toggle(nowMs()); playing = clock.playing; pos = clock.position(nowMs()) },
        onSpeed = { clock.setSpeed(it, nowMs()); speed = it },
        onSeek = ::seek,
        onDrag = { follow = false },
        onFollow = { follow = true; recentre++ }
    )
}

private fun nowMs() = System.nanoTime() / 1_000_000

/** The layout, apart from the clock, so it can be checked without a phone. */
@Composable
fun ReplayContent(
    d: ReplayData?, missing: Boolean, posMs: Long, playing: Boolean, speed: Int, follow: Boolean, recentre: Int,
    onBack: () -> Unit, onPlay: () -> Unit = {}, onSpeed: (Int) -> Unit = {}, onSeek: (Long) -> Unit = {},
    onDrag: () -> Unit = {}, onFollow: () -> Unit = {}
) {
    val c = LocalBento.current
    val u = LocalUnits.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(d?.let { formatDate(it.flight.summary.startMs) } ?: "Debrief", "Replay", onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body("This flight could not be opened.", c.tx) }
            WidePill("Back to debrief", onBack, strong = true)
            return@Column
        }
        if (d == null) { Body("Loading…", c.mu); return@Column }

        val p = ReplayTrack.at(d.samples, d.times, posMs)
        val here = GeoPoint(p.lat, p.lon)
        val first = d.samples.first()

        // The map: the whole track faint, the part flown so far bright, the glider with its heading.
        val cut = ReplayTrack.indexAt(d.pathTimes, posMs)
        val colours = remember(d, cut) { FlownColours(d.path.size, cut) }
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(22.dp))) {
            FlightMap(
                MapMarks(path = d.path, me = here, trackDeg = p.headingDeg?.toFloat(), takeoff = GeoPoint(first.lat, first.lon), pathColors = colours),
                Modifier.fillMaxSize(), follow = follow, zoom = 14.0, centre = here, recentre = recentre, onDrag = onDrag
            )
            Text(
                ReplayTrack.clock(posMs) + " · " + timeOfDay(first.t + posMs),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC111418)).padding(horizontal = 10.dp, vertical = 5.dp)
            )
            if (!follow) Text(
                "Follow", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(c.orange)
                    .clickable(role = Role.Button, onClick = onFollow).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Readout("Altitude", u.alt(p.altM), u.alt, c.sky, Modifier.weight(1.15f))
            Readout("Climb", u.climb(p.climb), u.climb, if (p.climb >= 0.3f) c.ok else if (p.climb <= -2f) c.pulse else c.tx, Modifier.weight(1f))
            Readout("Pulse", p.hr?.toString() ?: "—", "bpm", c.pulse, Modifier.weight(1f))
        }

        // Altitude with a moving cursor, then the scrub bar with the stops marked.
        val frac = ReplayTrack.fraction(posMs, d.durationMs)
        val stopMarks = remember(d) { d.stops.map { ReplayTrack.fraction(it.tMs, d.durationMs) } }
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Altitude", color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                    Kicker("${ReplayTrack.clock(posMs)} of ${ReplayTrack.clock(d.durationMs)}")
                }
                AltitudeCursorChart(d.chart, frac, stopMarks, Modifier.fillMaxWidth().height(84.dp)) { onSeek(ReplayTrack.atFraction(it, d.durationMs)) }
                ScrubBar(frac, stopMarks, Modifier.fillMaxWidth().height(36.dp)) { onSeek(ReplayTrack.atFraction(it, d.durationMs)) }
            }
        }

        // Controls: back a stop, play or pause, on a stop. Each step button names where it goes.
        val prev = ReplayTrack.previous(d.stops, posMs)
        val next = ReplayTrack.next(d.stops, posMs)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            StepButton("‹ ${prev?.label ?: "Start"}", prev != null, Modifier.weight(1f)) { prev?.let { onSeek(it.tMs) } }
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(c.orange).clickable(role = Role.Button, onClick = onPlay)
                    .semantics { contentDescription = if (playing) "Pause" else "Play" },
                contentAlignment = Alignment.Center
            ) { PlayGlyph(playing, Color.White, 24.dp) }
            StepButton("${next?.label ?: "End"} ›", next != null, Modifier.weight(1f)) { next?.let { onSeek(it.tMs) } }
        }
        SegmentPicker(ReplayClock.SPEEDS.map { "${it}x" }, ReplayClock.SPEEDS.indexOf(speed)) { onSpeed(ReplayClock.SPEEDS[it]) }
        Body("Drag the bar or the chart to any moment. The map follows the glider until you move it.", c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

/** Track colours for the map: bright up to and including [cut], faint after it. No list is copied per frame. */
private class FlownColours(override val size: Int, private val cut: Int) : AbstractList<Int>() {
    override fun get(index: Int): Int = if (index <= cut) Bright else Faint
    companion object {
        val Bright = Color(0xFFFF6A1A).toArgb()
        // Opaque, so the round ends of the short segments do not stack into beads.
        val Faint = Color(0xFFFFC7A6).toArgb()
    }
}

@Composable
private fun Readout(label: String, value: String, unit: String, color: Color, modifier: Modifier) {
    BTile(modifier.height(82.dp)) {
        Column { Kicker(label); ValueUnit(value, unit, 26.sp, color) }
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(c.tile)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) c.tx else c.mu.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            fontFamily = InterTight, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** A play triangle or two pause bars, drawn so they look the same on every phone. */
@Composable
private fun PlayGlyph(playing: Boolean, color: Color, side: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(side)) {
        if (playing) {
            val w = size.width * 0.3f
            drawRoundRect(color, Offset(size.width * 0.12f, 0f), Size(w, size.height), CornerRadius(3.dp.toPx()))
            drawRoundRect(color, Offset(size.width * 0.58f, 0f), Size(w, size.height), CornerRadius(3.dp.toPx()))
        } else {
            val path = Path().apply { moveTo(size.width * 0.18f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * 0.18f, size.height); close() }
            drawPath(path, color)
        }
    }
}

/** The altitude line with the part flown filled, a cursor at [frac] and faint lines at the stops. Tap or drag to move. */
@Composable
private fun AltitudeCursorChart(values: List<Float>, frac: Float, stops: List<Float>, modifier: Modifier, onScrub: (Float) -> Unit) {
    val c = LocalBento.current
    if (values.size < 2) return
    Canvas(
        modifier.scrubInput(onScrub).semantics { contentDescription = "Altitude through the flight, with the replay position" }
            .drawWithCache {
                val lo = values.min(); val span = (values.max() - lo).takeIf { it > 0.5f } ?: 1f
                val line = Path(); val area = Path()
                values.forEachIndexed { i, v ->
                    val x = size.width * i / (values.size - 1)
                    val y = size.height - (v - lo) / span * size.height * 0.9f
                    if (i == 0) { line.moveTo(x, y); area.moveTo(x, size.height); area.lineTo(x, y) } else { line.lineTo(x, y); area.lineTo(x, y) }
                }
                area.lineTo(size.width, size.height); area.close()
                onDrawBehind {
                    for (s in stops) drawLine(c.mu.copy(alpha = 0.3f), Offset(size.width * s, 0f), Offset(size.width * s, size.height), 1.dp.toPx())
                    val x = size.width * frac
                    drawPath(area, c.sky.copy(alpha = 0.1f))
                    clipRect(right = x) { drawPath(area, c.sky.copy(alpha = 0.22f)) }
                    drawPath(line, c.sky, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawLine(c.tx, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
                }
            }
    ) {}
}

/** A thick bar with the stops as ticks and a round handle at [frac]. Tap or drag anywhere on it. */
@Composable
private fun ScrubBar(frac: Float, stops: List<Float>, modifier: Modifier, onScrub: (Float) -> Unit) {
    val c = LocalBento.current
    Canvas(modifier.scrubInput(onScrub).semantics { contentDescription = "Replay position" }) {
        val r = 11.dp.toPx()
        val h = 8.dp.toPx()
        val y = size.height / 2
        val x0 = r; val x1 = size.width - r
        val x = x0 + (x1 - x0) * frac
        drawRoundRect(c.mu.copy(alpha = 0.28f), Offset(x0, y - h / 2), Size(x1 - x0, h), CornerRadius(h / 2))
        drawRoundRect(c.orange, Offset(x0, y - h / 2), Size(x - x0, h), CornerRadius(h / 2))
        for (s in stops) {
            val sx = x0 + (x1 - x0) * s
            drawCircle(if (s <= frac) Color.White else c.mu, 2.5.dp.toPx(), Offset(sx, y))
        }
        drawCircle(c.tx, r, Offset(x, y))
        drawCircle(c.tile, r * 0.45f, Offset(x, y))
    }
}

/** Touch anywhere to jump there, then drag; reports the fraction 0 to 1 across the width. */
private fun Modifier.scrubInput(onScrub: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        onScrub((down.position.x / size.width).coerceIn(0f, 1f))
        drag(down.id) { ch ->
            onScrub((ch.position.x / size.width).coerceIn(0f, 1f))
            ch.consume()
        }
    }
}

private fun timeOfDay(ms: Long): String = SimpleDateFormat("HH:mm:ss", Locale.UK).format(Date(ms))

/** The debrief's two buttons for the replay and the share card, side by side. */
@Composable
fun ReplayShareRow(onReplay: () -> Unit, onShareCard: () -> Unit) {
    val c = LocalBento.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Replay" to onReplay, "Share card" to onShareCard).forEachIndexed { i, (label, action) ->
            Row(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp)).background(c.tile)
                    .clickable(role = Role.Button, onClick = action),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                if (i == 0) { PlayGlyph(false, c.tx, 13.dp); Spacer(Modifier.size(9.dp)) }
                Text(label, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            }
        }
    }
}
