package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.RaceMap
import com.paraglidingatlas.garud.data.RacePhase
import com.paraglidingatlas.garud.data.TaskStatus
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.TaskLive
import kotlinx.coroutines.delay
import org.osmdroid.util.GeoPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// Step 27: the task map. For a racing pilot the map is the instrument: the map underneath, three task figures on top
// that change with the phase of the task, and height, climb, speed and wind small and always there. The map follows
// and zooms by itself; fingers are only for the two zoom buttons and for a look around, which snaps back.

/** One of the three figures on the task map. */
class RaceFigure(val label: String, val value: String, val unit: String = "", val tone: BoxTone = BoxTone.NORMAL)

private const val NONE = "—"

/** How long the map stays where the pilot dragged it before it goes back to following. */
internal const val LOOK_AROUND_MS = 12_000L

/** The line over the figures: where in the task the pilot is and what comes next. */
fun raceHeader(phase: RacePhase, s: TaskStatus): String {
    val task = s.task
    val name = s.next?.let { task.points.getOrNull(it)?.place?.name }.orEmpty()
    return when (phase) {
        RacePhase.START -> tr("Start") + " · " + name
        RacePhase.COURSE -> tr("TP {0} of {1}", task.number(s.next ?: 0), task.navCount) + " · " + name
        RacePhase.FINAL -> tr("Final glide") + " · " + (task.points.lastOrNull()?.place?.name ?: name)
        RacePhase.DONE -> tr("In goal")
    }
}

/** The three figures for [phase], left to right. Always three, so nothing on the page moves when the phase changes. */
fun raceFigures(phase: RacePhase, i: BoxInputs, tl: TaskLive, u: Units): List<RaceFigure> {
    val s = tl.status
    fun dist(m: Double?) = m?.let { u.dist(it) } ?: NONE
    return when (phase) {
        RacePhase.START -> {
            val gate = s.gateInMs
            val margin = boxText(BoxValue.START_ARRIVAL, i, u)
            listOf(
                if (gate != null && gate > 0) RaceFigure(tr("Start opens in"), countdown(gate))
                else RaceFigure(tr("Start"), tr("Open"), tone = BoxTone.LIFT),
                RaceFigure(tr("To the start edge"), dist(s.toEdgeM), u.dist),
                RaceFigure(margin.note ?: tr("At the start"), margin.value, margin.unit, margin.tone)
            )
        }
        RacePhase.COURSE -> {
            val arr = boxText(BoxValue.TP_ARRIVAL, i, u)
            listOf(
                RaceFigure(tr("To the edge"), dist(s.toEdgeM), u.dist),
                RaceFigure(tr("Height there"), arr.value, arr.unit, arr.tone),
                RaceFigure(tr("Task left"), dist(s.leftM), u.dist)
            )
        }
        RacePhase.FINAL -> {
            val g = tl.glide
            val a = g?.arrivalM
            val needed = g?.needed
            val made = i.glide?.toDouble()
            fun r(x: Double?) = x?.takeIf { it.isFinite() && it in 0.0..99.0 }?.let { String.format(Locale.US, "%.1f", it) } ?: NONE
            listOf(
                when {
                    !tl.goalHeightKnown -> RaceFigure(tr("Over goal"), NONE, u.alt, BoxTone.MUTED)
                    g != null && a == null -> RaceFigure(tr("Over goal"), tr("No progress"), tone = BoxTone.WARN)
                    a == null -> RaceFigure(tr("Over goal"), NONE, u.alt, BoxTone.MUTED)
                    else -> RaceFigure(if (tl.hasWind) tr("Over goal") else tr("Over goal, no wind yet"),
                        (if (a >= 0) "+" else "−") + u.alt(abs(a)), u.alt, if (a >= 0) BoxTone.LIFT else BoxTone.WARN)
                },
                RaceFigure(tr("Glide need / made"), r(needed) + " / " + r(made), "",
                    if (needed != null && made != null && made < needed) BoxTone.WARN else BoxTone.NORMAL),
                RaceFigure(tr("Time to goal"), g?.timeS?.takeIf { it.isFinite() && it >= 0 }?.let { countdown((it * 1000).toLong()) } ?: NONE)
            )
        }
        RacePhase.DONE -> listOf(
            RaceFigure(tr("Speed section"), s.speedSectionMs?.let { countdown(it) } ?: NONE),
            RaceFigure(tr("Task speed"), i.taskSpeedMs?.let { u.speed(it) } ?: NONE, u.speed),
            RaceFigure(tr("In goal at"), s.goalMs?.let { SimpleDateFormat("HH:mm", com.paraglidingatlas.garud.data.Lang.locale).format(Date(it)) } ?: NONE,
                tone = BoxTone.LIFT)
        )
    }
}

/** The task map page of the in-flight screen. [flown] is the task from the start of the recording, before the first fix. */
@Composable
internal fun RaceMapPage(live: LiveState, nav: Nav, tl: TaskLive?, flown: FlightTask?, i: BoxInputs, glove: Boolean) {
    val c = LocalBento.current
    val u = LocalUnits.current
    var follow by remember { mutableStateOf(true) }
    var recentre by remember { mutableIntStateOf(0) }
    var bias by remember { mutableIntStateOf(0) }
    val lastTouch = remember { longArrayOf(0L) }
    // A look around snaps back by itself: nobody steers a wing with a finger on the map.
    LaunchedEffect(follow) {
        while (!follow) {
            delay(500)
            if (System.currentTimeMillis() - lastTouch[0] >= LOOK_AROUND_MS) { follow = true; recentre++ }
        }
    }
    val s = tl?.status
    var phase by remember { mutableStateOf<RacePhase?>(null) }
    val now = s?.let { RaceMap.phase(phase, it, tl.glide, tl.hasWind) }
    LaunchedEffect(now) { phase = now }
    // A new leg starts on the automatic zoom again.
    LaunchedEffect(s?.next) { bias = 0 }

    val me = if (live.hasFix) GeoPoint(live.lat, live.lon) else null
    val aim = s?.let { RaceMap.aim(it) }
    val marks = remember(s, flown) {
        when {
            s != null -> taskMarks(s.task, s.route, s).let { m ->
                TaskMarks(m.cylinders, m.line, m.goalLine, aimFrom = if (aim != null) s.route.firstOrNull() else null, aim = aim)
            }
            flown != null -> taskMarks(flown, com.paraglidingatlas.garud.data.TaskGeo.optimised(flown).points)
            else -> null
        }
    }
    val frame = remember(s?.route, live.hasFix) {
        if (me != null) RaceMap.frame(doubleArrayOf(live.lat, live.lon), aim) else null
    }
    val flightAir by com.paraglidingatlas.garud.record.SafetyFeed.airspaces.collectAsStateWithLifecycle()
    val savedAir by com.paraglidingatlas.garud.data.AirspaceStore.near.collectAsStateWithLifecycle()
    val takeoff = live.takeoffLat?.let { la -> live.takeoffLon?.let { GeoPoint(la, it) } }
    val btn = if (glove) 64.dp else 56.dp

    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp))) {
        androidx.compose.runtime.CompositionLocalProvider(LocalCompactAirspaceLegend provides true) {
            FlightMap(
                MapMarks(nav.path, me, live.trackDeg, takeoff, places = emptyList(),
                    airspaces = flightAir.ifEmpty { savedAir?.items.orEmpty() },
                    thermals = com.paraglidingatlas.garud.data.ThermalSpots.shown(live.thermals, live.fixMs).map { sp ->
                        val at = com.paraglidingatlas.garud.data.ThermalSpots.at(sp, live.fixMs)
                        ThermalMark(at[0], at[1], u.climb(sp.climb.toFloat()), com.paraglidingatlas.garud.data.ThermalSpots.strength(sp, live.fixMs))
                    },
                    task = marks),
                Modifier.fillMaxSize(), follow = follow, zoom = 12.0, recentre = recentre,
                onDrag = { lastTouch[0] = System.currentTimeMillis(); if (follow) follow = false },
                fit = frame, zoomBias = bias
            )
        }

        // Top: where in the task, the start hint, the three figures.
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile.copy(alpha = 0.95f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                val head = when {
                    s != null && now != null -> raceHeader(now, s)
                    flown != null -> flown.name + " · " + tr("Waiting for GPS")
                    else -> tr("Waiting for GPS")
                }
                Text(head.uppercase(com.paraglidingatlas.garud.data.Lang.locale), color = c.mu, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(4.dp))
                val figs = if (tl != null && now != null) raceFigures(now, i, tl, u) else List(3) { RaceFigure("", NONE, tone = BoxTone.MUTED) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    figs.forEach { f -> FigureCell(f, Modifier.weight(1f)) }
                }
            }
            if (s != null && now == RacePhase.START) {
                val open = (s.gateInMs ?: 0L) == 0L
                val hint = RaceMap.startHint(s.task.startDir, s.insideStart, open)
                Row(Modifier.clip(RoundedCornerShape(14.dp)).background(if (hint.ok) c.ok else c.warn).padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text(hint.text, color = inkOn(if (hint.ok) c.ok else c.warn), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Left edge: the climb as a bar.
        ClimbBar(live.vario, u.climb(live.vario), Modifier.align(Alignment.CenterStart).padding(start = 8.dp, top = 40.dp))

        // Right edge: the two zoom buttons, and the way back to the automatic view.
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp, top = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End) {
            RoundButton("+", tr("Zoom in"), btn) { if (bias < RaceMap.MAX_BIAS) bias++; if (!follow) { follow = true; recentre++ } }
            RoundButton("−", tr("Zoom out"), btn) { if (bias > -RaceMap.MAX_BIAS) bias--; if (!follow) { follow = true; recentre++ } }
            if (!follow || bias != 0) Box(
                Modifier.height(btn).clip(RoundedCornerShape(18.dp)).background(c.orange)
                    .clickable { bias = 0; follow = true; recentre++ }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Text(tr("Auto"), color = inkOn(c.orange), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1) }
        }

        // Bottom: height, ground speed, wind. Over the map's credit line.
        Row(
            Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 18.dp).clip(RoundedCornerShape(16.dp))
                .background(c.tile.copy(alpha = 0.95f)).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Small(if (live.hasFix) u.alt(live.altM) else NONE, u.alt)
            Small(if (live.hasFix) u.speed(live.speedMs.toDouble()) else NONE, u.speed)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val w = live.wind
                if (w != null) { WindArrow(w.fromDeg.toFloat(), c.sky, Modifier.size(26.dp)); Spacer(Modifier.width(4.dp)) }
                Small(w?.let { u.speed(it.speed) } ?: NONE, if (w != null) u.speed else tr("wind"))
            }
        }
    }
}

@Composable
private fun FigureCell(f: RaceFigure, modifier: Modifier) {
    val c = LocalBento.current
    val col = when (f.tone) {
        BoxTone.LIFT -> c.ok; BoxTone.WARN -> c.warn; BoxTone.ALARM -> c.pulse; BoxTone.MUTED -> c.mu; BoxTone.SINK -> c.orange; BoxTone.NORMAL -> c.tx
    }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "${f.label}: ${f.value} ${f.unit}" }) {
        Text(f.label, color = c.mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            // A long value (two glides, "No progress") gets smaller type, never a second line.
            val size = when { f.value.length > 9 -> 19.sp; f.value.length > 6 -> 24.sp; else -> 30.sp }
            Text(f.value, color = col, fontSize = size, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1,
                softWrap = false, letterSpacing = (-0.5).sp)
            if (f.unit.isNotEmpty()) Text(" " + f.unit, color = c.mu, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1,
                modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun Small(value: String, unit: String) {
    val c = LocalBento.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
        Text(" $unit", color = c.mu, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
    }
}

@Composable
private fun RoundButton(sign: String, says: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        Modifier.size(size).clip(CircleShape).background(c.tile.copy(alpha = 0.95f)).clickable(onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center
    ) { Text(sign, color = c.tx, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
}

/** The climb as a bar from the middle: up green, down grey (sink on a glide is no warning). Full scale 4 m/s. */
@Composable
private fun ClimbBar(climb: Float, text: String, modifier: Modifier) {
    val c = LocalBento.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(c.tile.copy(alpha = 0.95f)).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.width(16.dp).height(150.dp)) {
            val mid = size.height / 2
            drawRect(c.ln, Offset(0f, 0f), Size(size.width, size.height))
            val f = (climb / 4f).coerceIn(-1f, 1f)
            if (f >= 0) drawRect(c.ok, Offset(0f, mid - mid * f), Size(size.width, mid * f))
            else drawRect(c.mu, Offset(0f, mid), Size(size.width, mid * -f))
            drawRect(c.tx, Offset(0f, mid - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
        }
        Spacer(Modifier.height(4.dp))
        Text(text, color = if (climb >= 0.1f) c.ok else c.tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
    }
}

/** An arrow the way the wind blows, on a north-up map. */
@Composable
private fun WindArrow(fromDeg: Float, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        rotate(fromDeg + 180f) {
            val w = size.width; val h = size.height
            val p = Path().apply {
                moveTo(w / 2, h * 0.05f); lineTo(w * 0.85f, h * 0.55f); lineTo(w * 0.6f, h * 0.55f)
                lineTo(w * 0.6f, h * 0.95f); lineTo(w * 0.4f, h * 0.95f); lineTo(w * 0.4f, h * 0.55f); lineTo(w * 0.15f, h * 0.55f); close()
            }
            drawPath(p, color)
        }
    }
}
