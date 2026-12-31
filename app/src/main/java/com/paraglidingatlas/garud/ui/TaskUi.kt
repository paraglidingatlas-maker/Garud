package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.GoalKind
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.TaskStatus
import com.paraglidingatlas.garud.data.TaskStore
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.record.LiveState
import com.paraglidingatlas.garud.record.TaskLive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 4, I4-task: the task on the map, the in-flight Task page, the debrief tile and the home tile.

/** The task's cylinders (with what is reached and next) and a line: the optimised route. */
fun taskMarks(task: FlightTask, line: List<DoubleArray>, status: TaskStatus? = null): TaskMarks = TaskMarks(
    cylinders = task.points.mapIndexedNotNull { i, p ->
        if (p.kind == TpKind.TAKEOFF) return@mapIndexedNotNull null
        if (i == task.goalIndex && task.goal == GoalKind.LINE) return@mapIndexedNotNull null
        TaskCircle(p.place.lat, p.place.lon, p.radiusM, tagged = status?.tagged?.getOrNull(i) != null, next = status?.next == i)
    },
    line = line,
    goalLine = TaskGeo.goalLine(task)
)

private fun localClock(ms: Long) = SimpleDateFormat("HH:mm:ss", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/** "12:30" for minutes and seconds, "1:02:30" past an hour. */
fun countdown(ms: Long): String {
    val s = (ms + 999) / 1000
    return if (s >= 3600) String.format(Locale.UK, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    else String.format(Locale.UK, "%d:%02d", s / 60, s % 60)
}

/** The in-flight Task page: next point, distance to its edge, start gate, distance left, final glide, a strip of the task. */
@Composable
fun TaskPage(live: LiveState, tl: TaskLive?, flown: FlightTask?) {
    val c = LocalBento.current
    if (tl == null) {
        // No fix yet: the task's name, its first point and the strip, so the page is not an empty tile.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BTile(Modifier.fillMaxWidth().weight(1f), bg = c.hero, fg = Color.White, pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("Task") + (flown?.let { " · ${it.name}" } ?: ""), Color.White.copy(alpha = 0.7f))
                    Big(tr("Waiting for GPS"), 30.sp, Color.White)
                    flown?.points?.getOrNull(flown.firstNavIndex)?.let { p ->
                        Text(tr("First: {0}", p.place.name), color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (flown != null) BTile(Modifier.fillMaxWidth().height(44.dp), pad = 10.dp) {
                TaskStrip(flown, emptyList(), flown.firstNavIndex, Modifier.fillMaxSize())
            }
        }
        return
    }
    val u = LocalUnits.current
    val s = tl.status
    val task = s.task
    val nx = s.next
    val margin = Settings.state.collectAsStateWithLifecycle().value.finalGlideMarginM
    PageSplit(hero = { heroM ->
        BTile(heroM, bg = c.hero, fg = Color.White, pad = 16.dp) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val roomy = maxHeight >= 240.dp
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val turn = if (nx != null) s.bearingDeg?.let { b -> live.trackDeg?.let { Glide.turn(it.toDouble(), b).toFloat() } } else null
                        if (nx != null) { TaskArrow(turn, Modifier.size(if (roomy) 56.dp else 46.dp)); Spacer(Modifier.width(12.dp)) }
                        Column(Modifier.weight(1f)) {
                            Kicker(if (nx != null) "TP ${task.number(nx)} of ${task.navCount} · ${task.points[nx].kind.label}" else tr("Task complete"),
                                Color.White.copy(alpha = 0.7f))
                            Text(if (nx != null) task.points[nx].place.name else tr("Goal"), color = Color.White, fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val big = minOf(84f, (maxHeight.value - 22f) * 0.9f).coerceAtLeast(28f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (nx == null) {
                                Text(tr("In goal"), color = c.ok, fontSize = big.sp, lineHeight = big.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                                s.goalMs?.let { Text("at ${localClock(it)}", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
                            } else {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(s.toEdgeM?.let { u.dist(it) } ?: "", color = Color.White, fontSize = big.sp, lineHeight = big.sp,
                                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, letterSpacing = (-2).sp, maxLines = 1)
                                    Text(" ${u.dist}", color = Color.White.copy(alpha = 0.7f), fontSize = (big * 0.34f).coerceAtMost(28f).sp,
                                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.padding(bottom = (big * 0.12f).dp))
                                }
                                val isLine = nx == task.goalIndex && task.goal == GoalKind.LINE
                                val exitFromInside = nx == task.sssIndex && task.startDir == StartDir.EXIT && s.insideStart
                                Text(when { isLine -> tr("to the goal line"); exitFromInside -> tr("out to the start edge"); else -> tr("to the cylinder edge") },
                                    color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight, maxLines = 1)
                            }
                        }
                    }
                    val started = task.sssIndex == null || s.startMs != null
                    val line = when {
                        nx == null -> s.speedSectionMs?.let { tr("Speed section {0}", countdown(it)) } ?: tr("Task complete")
                        !started && s.gateInMs != null && s.gateInMs!! > 0 -> tr("Start opens in {0}", countdown(s.gateInMs!!))
                        !started -> tr("Start open") + if (task.startDir == StartDir.EXIT && s.insideStart) tr(" · you are in the cylinder") else ""
                        else -> tr("Left on route {0} {1}", u.dist(s.leftM), u.dist)
                    }
                    Text(line, color = if (!started && (s.gateInMs ?: 0) == 0L) c.ok else Color.White.copy(alpha = 0.9f), fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        }) {
        FinalGlideTile(tl, margin)
        BTile(Modifier.fillMaxWidth().height(44.dp), pad = 10.dp) { TaskStrip(task, s.tagged, s.next, Modifier.fillMaxSize()) }
    }
}

@Composable
private fun FinalGlideTile(tl: TaskLive, margin: Double) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val g = tl.glide
    val started = tl.status.task.sssIndex == null || tl.status.startMs != null
    BTile(Modifier.fillMaxWidth().height(108.dp)) {
        Column {
            Kicker(tr("Final glide to goal · estimate"))
            // One short line instead of empty numbers when there is nothing to estimate.
            val none = when {
                tl.status.madeGoal -> tr("In goal.")
                !tl.goalHeightKnown -> tr("Goal height unknown.")
                g == null && !started -> tr("Final glide shows after the start.")
                g == null -> tr("No glide estimate yet.")
                else -> null
            }
            if (none != null || g == null) { Body(none ?: tr("No glide estimate yet."), c.mu, 15.sp); return@Column }
            // Red is for SOS and crash only: out of reach is the warning colour.
            val (verdict, col) = when (g.reach) {
                Glide.Reach.EASY -> tr("In reach") to c.ok
                Glide.Reach.TIGHT -> tr("Tight") to c.warn
                else -> tr("Out of reach") to c.warn
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val a = g.arrivalM
                    if (a == null) {
                        Text(tr("No progress"), color = c.warn, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                        Kicker(tr("into this wind"))
                    } else {
                        Text((if (a >= 0) "+" else "") + u.height(kotlin.math.abs(a)), color = if (a >= 0) c.tx else c.warn,
                            fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                        Kicker((if (a >= 0) tr("above") else tr("short of")) + tr(" goal + {0}", u.height(margin)) + if (!tl.hasWind) tr(" · no wind yet") else "")
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(verdict, color = col, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
                    val parts = listOfNotNull(
                        g.needed?.let { "need " + String.format(Locale.US, "%.1f", it) },
                        g.expected?.let { "expect " + String.format(Locale.US, "%.1f", it) })
                    if (parts.isNotEmpty()) Kicker(parts.joinToString(" · "))
                }
            }
        }
    }
}

/** The task as a row of dots: filled when reached, an orange ring for the next. */
@Composable
fun TaskStrip(task: FlightTask, tagged: List<Long?>, next: Int?, modifier: Modifier) {
    val c = LocalBento.current
    val idx = (task.firstNavIndex until task.points.size).toList()
    Canvas(modifier) {
        if (idx.isEmpty()) return@Canvas
        val r = minOf(size.height / 2 - 2.dp.toPx(), 10.dp.toPx())
        val step = if (idx.size == 1) 0f else (size.width - 2 * r) / (idx.size - 1)
        fun x(k: Int) = if (idx.size == 1) size.width / 2 else r + k * step
        val y = size.height / 2
        for (k in 1 until idx.size) {
            val done = tagged.getOrNull(idx[k]) != null
            drawLine(if (done) c.ok else c.ln, Offset(x(k - 1), y), Offset(x(k), y), 3.dp.toPx())
        }
        idx.forEachIndexed { k, i ->
            val done = tagged.getOrNull(i) != null
            val col = when { done -> c.ok; next == i -> c.orange; else -> c.mu }
            if (done) drawCircle(col, r, Offset(x(k), y))
            else { drawCircle(c.tile, r, Offset(x(k), y)); drawCircle(col, r - 1.5.dp.toPx(), Offset(x(k), y), style = Stroke(3.dp.toPx())) }
        }
    }
}

/** Which way to turn for the next turnpoint; straight up is straight ahead. */
@Composable
private fun TaskArrow(turnDeg: Float?, modifier: Modifier) {
    val c = LocalBento.current
    Canvas(modifier) {
        drawCircle(c.bg, size.minDimension / 2)
        if (turnDeg == null) return@Canvas
        rotate(turnDeg) {
            val w = size.width; val h = size.height
            val p = Path().apply {
                moveTo(w / 2, h * 0.14f); lineTo(w * 0.76f, h * 0.52f); lineTo(w * 0.58f, h * 0.52f)
                lineTo(w * 0.58f, h * 0.84f); lineTo(w * 0.42f, h * 0.84f); lineTo(w * 0.42f, h * 0.52f); lineTo(w * 0.24f, h * 0.52f); close()
            }
            drawPath(p, c.ok)
        }
    }
}

// ---------- debrief ----------

/** What the debrief tile shows, worked out off the main thread. */
class TaskDebrief(val task: FlightTask, val progress: TaskProgress, val status: TaskStatus, val route: List<DoubleArray>, val speedDistM: Double?)

/** The debrief's Task tile: shows only for flights saved with a task. */
@Composable
fun FlightTaskTile(flight: Flight) {
    val context = LocalContext.current
    val c = LocalBento.current
    val u = LocalUnits.current
    var d by remember(flight) { mutableStateOf<TaskDebrief?>(null) }
    LaunchedEffect(flight) {
        d = withContext(Dispatchers.Default) {
            val task = withContext(Dispatchers.IO) { FlightStore.loadTask(context, flight.summary.id) } ?: return@withContext null
            if (flight.samples.isEmpty()) return@withContext null
            val p = TaskProgress.replay(task, flight.samples)
            val last = flight.samples.last()
            val st = p.status(last.t, last.lat, last.lon)
            val sss = task.sssIndex
            val speedDist = sss?.let { TaskGeo.optimise(TaskGeo.cylinders(task, it, startTaken = true).take(task.essIndex - it + 1)).distM }
            TaskDebrief(task, p, st, TaskGeo.optimised(task).points, speedDist)
        }
    }
    val x = d ?: return
    val s = x.status
    val task = x.task
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(tr("Task · {0}", task.name), modifier = Modifier.weight(1f))
                Text(if (s.madeGoal) tr("Goal") else tr("Not in goal"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (s.madeGoal) c.ok else c.mu).padding(horizontal = 8.dp, vertical = 3.dp))
            }
            val ss = s.speedSectionMs
            if (ss != null) {
                val kmh = x.speedDistM?.let { it / (ss / 1000.0) }
                Big(countdown(ss), 34.sp)
                Kicker(tr("Speed section") + (kmh?.let { " · ${u.speed(it)} ${u.speed}" } ?: ""))
            } else if (!s.madeGoal) {
                Big("${u.dist(s.leftM)} ${u.dist}", 34.sp)
                Kicker(tr("short of goal, along the optimised route from where the track ends"))
            }
            Column {
                task.points.forEachIndexed { i, p ->
                    if (p.kind == TpKind.TAKEOFF) return@forEachIndexed
                    val t = s.tagged.getOrNull(i)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (t != null) c.ok else c.ln))
                        Spacer(Modifier.width(10.dp))
                        Text("${task.number(i)}  ${p.place.name}", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Kicker(t?.let { localClock(it) } ?: tr("not reached"), if (t != null) c.tx else c.mu)
                    }
                }
            }
            val path = remember(flight) { flight.samples.map { doubleArrayOf(it.lat, it.lon) } }
            Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))) {
                FlightMap(MapMarks(path = path, task = taskMarks(task, x.route, s)), Modifier.fillMaxSize(), follow = false, zoom = 10.0,
                    centre = task.points.firstOrNull()?.let { org.osmdroid.util.GeoPoint(it.place.lat, it.place.lon) })
            }
        }
    }
}

// ---------- home ----------

@Composable
fun TaskTileContent(big: Boolean) {
    val c = LocalBento.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { TaskStore.ensureLoaded(context) } }
    val t by TaskStore.active.collectAsStateWithLifecycle()
    var km by remember(t) { mutableStateOf<Double?>(null) }
    LaunchedEffect(t) { km = t?.let { withContext(Dispatchers.Default) { TaskGeo.optimised(it).distM } } }
    val u = LocalUnits.current
    Column(Modifier.fillMaxSize(), verticalArrangement = if (big) Arrangement.SpaceBetween else Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (t != null) c.ok else c.mu))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Kicker(tr("Task"))
                Text(t?.name ?: tr("Set one up"), fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (big) Body(t?.let { "${it.navCount} points" + (km?.let { k -> " · ${u.dist(k)} ${u.dist}" } ?: "") } ?: tr("Turnpoints, start gate and goal for the Task page."), c.mu, 13.sp)
    }
}

/** Start gates for a line of text: "12:00 UTC, 12:15 UTC". */
fun gatesLine(gates: List<String>): String = if (gates.isEmpty()) tr("No start gate") else gates.joinToString(", ") { "$it UTC" }
