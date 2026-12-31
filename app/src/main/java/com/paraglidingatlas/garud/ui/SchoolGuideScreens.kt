package com.paraglidingatlas.garud.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.Federation
import com.paraglidingatlas.garud.data.GuideNote
import com.paraglidingatlas.garud.data.Licence
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.LiveApi
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.PilotCard
import com.paraglidingatlas.garud.data.PilotReady
import com.paraglidingatlas.garud.data.SampleSchool
import com.paraglidingatlas.garud.data.School
import com.paraglidingatlas.garud.data.SchoolApi
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.SharedFlight
import com.paraglidingatlas.garud.data.SharedFlightRow
import com.paraglidingatlas.garud.data.SignOff
import com.paraglidingatlas.garud.data.Tour
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourRules
import com.paraglidingatlas.garud.data.TourSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 8, 8.3: the guide's side of the dashboard. From a pilot in the guide view: the pilot card (today's
 * readiness, the flights the pilot shows, skills to sign off), and the review of one flight with comments pinned
 * to moments of it. In demo mode with no service the sample group has invented flights ([SampleSchool]).
 */

/** How this phone reaches a group's dashboard as its guide: the real service, or the sample group. */
class GuideAccess(val api: SchoolApi, val code: String, val token: String, val sample: Boolean, val by: String)

@Composable
fun rememberGuideAccess(): GuideAccess? {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Tour.ensureLoaded(context) } }
    val session by Tour.state.collectAsStateWithLifecycle()
    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    val live = Live.api
    val name = prefs.pilotName.trim()
    return remember(session, demo, live, name) {
        when {
            live is SchoolApi && session.role == TourRole.GUIDE && session.inGroup ->
                GuideAccess(live, session.code, session.guideToken, false, name.ifBlank { tr("Your guide") })
            live == null && demo -> GuideAccess(SampleSchool, TourSample.ID_PREFIX, "", true, name.ifBlank { tr("Sample guide") })
            else -> null
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// The pilot card
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun TourPilotScreen(pilotId: String, onBack: () -> Unit, onFlight: (Long) -> Unit) {
    val access = rememberGuideAccess()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf<PilotReady?>(null) }
    var card by remember { mutableStateOf<PilotCard?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(access?.code, pilotId, reload) {
        val a = access ?: return@LaunchedEffect
        val group = withContext(Dispatchers.IO) {
            if (a.sample) TourSample.group(System.currentTimeMillis())
            else (Live.api as? LiveApi)?.getGroup(a.code, a.token)?.valueOrNull()
        }
        group?.pilots?.firstOrNull { it.id == pilotId }?.let { name = it.name; ready = it.ready }
        when (val r = withContext(Dispatchers.IO) { a.api.groupPilot(a.code, a.token, pilotId) }) {
            is LiveResult.Ok -> { card = r.value; problem = null }
            is LiveResult.Failed -> problem = School.problem(r)
        }
    }

    fun act(block: suspend (GuideAccess) -> LiveResult<Unit>) {
        val a = access ?: return
        if (busy) return
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { block(a) }
            busy = false
            problem = (r as? LiveResult.Failed)?.let { School.problem(it) }
            reload++
        }
    }

    TourPilotContent(
        name = name, ready = ready, card = card, available = access != null, sample = access?.sample == true,
        by = access?.by ?: "", problem = problem, busy = busy, now = System.currentTimeMillis(),
        onBack = onBack, onFlight = onFlight,
        onSign = { skill, note -> act { it.api.groupSign(it.code, it.token, pilotId, skill, note, it.by) } },
        onUnsign = { skill -> act { it.api.groupUnsign(it.code, it.token, pilotId, skill) } }
    )
}

/** The pilot card's layout, apart from the service, so it can be checked without a phone. */
@Composable
fun TourPilotContent(
    name: String, ready: PilotReady?, card: PilotCard?, available: Boolean, sample: Boolean, by: String,
    problem: String?, busy: Boolean, now: Long,
    onBack: () -> Unit, onFlight: (Long) -> Unit, onSign: (String, String) -> Unit, onUnsign: (String) -> Unit
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(if (sample) tr("Tour · sample pilot") else tr("Tour · pilot"), name.ifBlank { tr("Pilot") }, onBack)
        if (!available) {
            BTile(Modifier.fillMaxWidth(), pad = 18.dp) { Body(tr("Open this from the guide view of your group."), c.mu, 14.sp) }
            return@Column
        }
        problem?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }

        // Readiness.
        val fresh = ready?.takeIf { School.sameDay(it.atMs, now) }
        BTile(Modifier.fillMaxWidth(), bg = if (fresh != null) c.soft else c.tile, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Kicker(tr("Readiness today"), if (fresh != null) c.softTx else c.mu)
                if (fresh != null) {
                    Big(fresh.score?.let { "$it of 100" } ?: tr("Check done"), 30.sp)
                    if (fresh.focus.isNotBlank()) Body(fresh.focus, c.tx, 15.sp)
                    Kicker(tr("Checked {0} · against the pilot's own usual", TourRules.age(fresh.atMs, now)), c.softTx)
                } else {
                    Body(tr("No check today, or the pilot does not show it."), c.mu, 15.sp)
                }
            }
        }

        // Flights.
        Kicker(tr("Flights the pilot shows you"))
        val flights = card?.flights
        when {
            flights == null && problem == null -> Body(tr("Reading…"), c.mu, 14.sp)
            flights.isNullOrEmpty() -> BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Body(tr("None yet. The pilot chooses under Tour, \"What your guide sees\". Flights flown in this group then arrive when the pilot's phone has signal."), c.mu, 14.sp)
            }
            else -> Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                flights.forEachIndexed { i, f ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    SharedFlightLine(f) { onFlight(f.id) }
                }
            }
        }

        // Sign-offs.
        Kicker(tr("Skills you have seen"))
        val signed = School.bySkill(card?.signoffs.orEmpty())
        var open by remember { mutableStateOf<String?>(null) }
        var note by remember { mutableStateOf("") }
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
            Licence.skills(Federation.OTHER).forEachIndexed { i, skill ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                val s = signed[skill.id]
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(if (s != null) c.ok else c.mu.copy(alpha = 0.3f)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(skill.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                            if (s != null) Kicker(signedLine(s), c.ok)
                        }
                        Spacer(Modifier.width(8.dp))
                        when {
                            s != null -> Pill(tr("Take back"), { if (!busy) onUnsign(skill.id) })
                            open != skill.id -> Pill(tr("Sign off"), { open = skill.id; note = "" })
                        }
                    }
                    if (s != null && s.note.isNotBlank()) Body(s.note, c.mu, 14.sp)
                    if (s == null && open == skill.id) {
                        BentoField(tr("A few words (optional)"), note, { note = it.take(School.MAX_SIGN_NOTE) }, tr("Clean, held for 30 s"), onTile = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(tr("Sign off as {0}", by), { if (!busy) { onSign(skill.id, note.trim()); open = null } }, strong = true)
                            Pill(tr("Cancel"), { open = null })
                        }
                    }
                }
            }
        }
        Body(tr("A sign-off is a note in the pilot's own logbook in Garud, with your name and the date. It is not a licence or a rating."), c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

fun signedLine(s: SignOff): String =
    tr("Signed {0}", dayText(s.atMs)) + (if (s.by.isNotBlank()) " · ${s.by}" else "") + (if (s.group.isNotBlank()) " · ${s.group}" else "")

/** "2 January 2027 · Kerio View" over "1:20 · 12.4 km · 2 900 m · pulse · 2 comments". */
@Composable
private fun SharedFlightLine(f: SharedFlightRow, onClick: () -> Unit) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(listOf(f.date.ifBlank { dayText(f.startMs) }, f.site).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Kicker(sharedFlightFacts(f))
        }
        Text("›", color = c.mu, fontSize = 22.sp)
    }
}

fun sharedFlightFacts(f: SharedFlightRow): String {
    val parts = arrayListOf(ShareCard.airtime(f.durS), String.format(Locale.US, "%.1f km", f.distKm), "${formatThousands(f.maxAltM)} m")
    if (f.pulse) parts += tr("pulse")
    if (f.notes > 0) parts += if (f.notes == 1) tr("1 comment") else tr("{0} comments", f.notes)
    return parts.joinToString(" · ")
}

// ---------------------------------------------------------------------------------------------------------------
// One flight, with comments
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun GuideFlightScreen(flightId: Long, onBack: () -> Unit) {
    val access = rememberGuideAccess()
    val scope = rememberCoroutineScope()
    var flight by remember { mutableStateOf<SharedFlight?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(access?.code, flightId, reload) {
        val a = access ?: return@LaunchedEffect
        when (val r = withContext(Dispatchers.IO) { a.api.groupFlight(a.code, a.token, flightId) }) {
            is LiveResult.Ok -> { flight = r.value; problem = null }
            is LiveResult.Failed -> problem = School.problem(r)
        }
    }

    fun <T> act(block: suspend (GuideAccess) -> LiveResult<T>) {
        val a = access ?: return
        if (busy) return
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { block(a) }
            busy = false
            problem = (r as? LiveResult.Failed)?.let { School.problem(it) }
            reload++
        }
    }

    GuideFlightContent(
        flight = flight, available = access != null, problem = problem, busy = busy, onBack = onBack,
        onAdd = { tS, text -> act { it.api.groupAddNote(it.code, it.token, flightId, tS, text) } },
        onRemove = { id -> act { it.api.groupDeleteNote(it.code, it.token, id) } }
    )
}

/** The flight review's layout, apart from the service, so it can be checked without a phone. */
@Composable
fun GuideFlightContent(
    flight: SharedFlight?, available: Boolean, problem: String?, busy: Boolean, onBack: () -> Unit,
    onAdd: (Int?, String) -> Unit, onRemove: (Long) -> Unit, startAt: Int? = null
) {
    val c = LocalBento.current
    var at by remember(flight?.id) { mutableStateOf(startAt) } // index into the flight's points, or null
    var text by remember(flight?.id) { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(flight?.let { listOf(it.date, it.site).filter { s -> s.isNotBlank() }.joinToString(" · ") }?.ifBlank { null } ?: tr("Flight"),
            tr("Flight review"), onBack)
        problem?.let { Body(it, c.orange, 14.sp, FontWeight.Bold) }
        if (!available) { Body(tr("Open this from a pilot in the guide view of your group."), c.mu, 14.sp); return@Column }
        val f = flight
        if (f == null) { if (problem == null) Body(tr("Reading the flight…"), c.mu, 14.sp); return@Column }
        if (f.sample) Body(tr("Sample flight: invented, so you can try the comments."), c.mu, 13.sp)

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Fact(tr("Airtime"), ShareCard.airtime(f.durS))
                Fact(tr("Distance"), String.format(Locale.US, "%.1f km", f.distKm))
                Fact(tr("Highest"), "${formatThousands(f.maxAltM)} m")
                Fact(tr("Best climb"), String.format(Locale.US, "%.1f m/s", f.maxClimb))
            }
        }

        val notes = remember(f.notes) { School.ordered(f.notes) }
        val pinned = notes.filter { it.tS != null }
        val marks = pinned.map { School.nearest(f.t, it.tS ?: 0) }

        BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("The track · green where it climbed"))
                TrackSketch(f, marks, at, Modifier.fillMaxWidth().height(210.dp))
                Kicker(tr("Height · touch or drag to pick a moment"))
                HeightPicker(f, marks, at, Modifier.fillMaxWidth().height(120.dp)) { at = it }
                val i = at
                if (i != null && i in f.t.indices) {
                    val pulse = f.pulse?.getOrNull(i)?.takeIf { it >= 0 }
                    Body(listOfNotNull(School.clock(f.t[i]), "${formatThousands(f.alt[i])} m", String.format(Locale.US, "%+.1f m/s", f.climb[i]),
                        pulse?.let { if (it >= 60) tr("pulse raised") else if (it >= 30) tr("pulse a little up") else tr("pulse calm") }).joinToString(" · "),
                        c.tx, 15.sp, FontWeight.Bold)
                } else Body(tr("No moment picked: a comment is for the whole flight."), c.mu, 14.sp)
            }
        }
        f.pulse?.let { p ->
            BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("Pulse against the pilot's own calm · not a health measure"))
                    BentoChart(p.map { if (it >= 0) it.toFloat() else null }, c.pulse, tr("Pulse level through the flight"),
                        marks = marks.map { it.toFloat() / (f.t.size - 1).coerceAtLeast(1) }, height = 90.dp)
                }
            }
        }

        // Write a comment.
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val i = at?.takeIf { it in f.t.indices }
                BentoField(if (i != null) tr("Comment at {0}", School.clock(f.t[i])) else tr("Comment on the whole flight"), text,
                    { text = it.take(School.MAX_NOTE) }, tr("What you saw, and what to try next time"), onTile = true)
                WidePill(if (busy) tr("Saving…") else tr("Add the comment"), {
                    if (!busy && text.isNotBlank()) { onAdd(i?.let { f.t[it] }, text.trim()); text = "" }
                }, strong = true)
                if (i != null) Pill(tr("Not at a moment: clear the pick"), { at = null })
                Body(tr("The pilot reads it on this flight in their own Garud, at the moment you picked."), c.mu, 13.sp)
            }
        }

        // The comments.
        if (notes.isNotEmpty()) Kicker(if (notes.size == 1) tr("1 comment") else tr("{0} comments", notes.size))
        notes.forEach { n ->
            val number = pinned.indexOf(n).takeIf { it >= 0 }?.plus(1)
            BTile(Modifier.fillMaxWidth(), pad = 14.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(c.tx).clickable(enabled = n.tS != null) { at = School.nearest(f.t, n.tS ?: 0) },
                        contentAlignment = Alignment.Center) {
                        Text(number?.toString() ?: "•", color = c.bg, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Kicker(n.tS?.let { "At ${School.clock(it)}" } ?: tr("Whole flight"))
                        Body(n.text, c.tx, 15.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Pill(tr("Remove"), { if (!busy) onRemove(n.id) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Kicker(label, Color(0xFF9BA3AF))
        Text(value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, maxLines = 1)
    }
}

/** The numbered circle of a comment, drawn on a canvas. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.mark(at: Offset, label: String, fill: Color, ink: Color) {
    drawCircle(fill, 9.dp.toPx(), at)
    val p = Paint().apply { color = ink.toArgb(); textSize = 11.sp.toPx(); textAlign = Paint.Align.CENTER; isFakeBoldText = true; isAntiAlias = true }
    drawContext.canvas.nativeCanvas.drawText(label, at.x, at.y - (p.ascent() + p.descent()) / 2, p)
}

/** The flown line seen from above, north up and to scale, with the comments' numbers and the picked moment. */
@Composable
fun TrackSketch(f: SharedFlight, marks: List<Int>, at: Int?, modifier: Modifier = Modifier) {
    val c = LocalBento.current
    Canvas(modifier.clip(RoundedCornerShape(14.dp)).background(c.bg).semantics { contentDescription = tr("The flown track from above") }) {
        val n = f.lat.size
        if (n < 2) return@Canvas
        val k = cos(Math.toRadians(f.lat[0]))
        val xs = f.lon.map { it * k }
        val minX = xs.min(); val maxX = xs.max(); val minY = f.lat.min(); val maxY = f.lat.max()
        val pad = 18.dp.toPx()
        val scale = minOf((size.width - 2 * pad) / (maxX - minX).coerceAtLeast(1e-6), (size.height - 2 * pad) / (maxY - minY).coerceAtLeast(1e-6))
        val ox = (size.width - (maxX - minX) * scale).toFloat() / 2
        val oy = (size.height - (maxY - minY) * scale).toFloat() / 2
        fun pt(i: Int) = Offset(ox + ((xs[i] - minX) * scale).toFloat(), size.height - oy - ((f.lat[i] - minY) * scale).toFloat())
        val w = 2.5.dp.toPx()
        for (i in 1 until n) drawLine(if (f.climb[i] > 0.3) c.ok else c.mu.copy(alpha = 0.7f), pt(i - 1), pt(i), w, StrokeCap.Round)
        // Take-off: a small triangle; landing: a square.
        val s = pt(0); val t = 6.dp.toPx()
        drawPath(Path().apply { moveTo(s.x, s.y - t); lineTo(s.x + t, s.y + t); lineTo(s.x - t, s.y + t); close() }, c.tx)
        val e = pt(n - 1)
        drawRect(c.tx, Offset(e.x - t * 0.8f, e.y - t * 0.8f), androidx.compose.ui.geometry.Size(t * 1.6f, t * 1.6f))
        marks.forEachIndexed { j, i -> if (i in 0 until n) mark(pt(i), "${j + 1}", c.tx, c.bg) }
        if (at != null && at in 0 until n) {
            drawCircle(c.orange, 7.dp.toPx(), pt(at))
            drawCircle(Color.White, 3.dp.toPx(), pt(at))
        }
    }
}

/** The height line; a touch or a drag picks the moment under the finger. */
@Composable
fun HeightPicker(f: SharedFlight, marks: List<Int>, at: Int?, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = LocalBento.current
    val n = f.alt.size
    fun index(x: Float, width: Int): Int = ((x / width.coerceAtLeast(1)) * (n - 1)).roundToInt().coerceIn(0, n - 1)
    Canvas(
        modifier.semantics { contentDescription = tr("Height through the flight. Touch to pick a moment.") }
            .pointerInput(f.id) { detectTapGestures { onPick(index(it.x, size.width)) } }
            .pointerInput(f.id) { detectHorizontalDragGestures { change, _ -> onPick(index(change.position.x, size.width)) } }
    ) {
        if (n < 2) return@Canvas
        val lo = f.alt.min().toFloat(); val hi = f.alt.max().toFloat()
        val span = (hi - lo).takeIf { it > 1f } ?: 1f
        val top = 20.dp.toPx()
        fun x(i: Int) = size.width * i / (n - 1)
        fun y(i: Int) = size.height - (f.alt[i] - lo) / span * (size.height - top)
        val line = Path(); val fill = Path()
        line.moveTo(x(0), y(0)); fill.moveTo(x(0), size.height); fill.lineTo(x(0), y(0))
        for (i in 1 until n) { line.lineTo(x(i), y(i)); fill.lineTo(x(i), y(i)) }
        fill.lineTo(x(n - 1), size.height); fill.close()
        drawPath(fill, c.sky.copy(alpha = 0.14f))
        drawPath(line, c.sky, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawLine(c.ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        marks.forEachIndexed { j, i ->
            if (i in 0 until n) {
                drawLine(c.mu.copy(alpha = 0.45f), Offset(x(i), top), Offset(x(i), size.height), 1.5.dp.toPx())
                mark(Offset(x(i).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), 9.dp.toPx()), "${j + 1}", c.tx, c.bg)
            }
        }
        if (at != null && at in 0 until n) {
            drawLine(c.orange, Offset(x(at), 0f), Offset(x(at), size.height), 2.dp.toPx())
            drawCircle(c.orange, 6.dp.toPx(), Offset(x(at), y(at)))
        }
    }
}
