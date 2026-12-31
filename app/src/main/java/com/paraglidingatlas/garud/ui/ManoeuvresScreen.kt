package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.CollapseResult
import com.paraglidingatlas.garud.data.Collapses
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightManoeuvres
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.ManoeuvreNumbers
import com.paraglidingatlas.garud.data.ManoeuvreStore
import com.paraglidingatlas.garud.data.ManoeuvreSuggestion
import com.paraglidingatlas.garud.data.ManoeuvreTag
import com.paraglidingatlas.garud.data.ManoeuvreType
import com.paraglidingatlas.garud.data.Manoeuvres
import com.paraglidingatlas.garud.data.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.5 and 7.6: what the data says about one flight's motion, worked out off the main thread. */
class MotionFindings(val motion: Motion, val suggestions: List<ManoeuvreSuggestion>, val collapses: CollapseResult) {
    companion object {
        fun of(f: Flight): MotionFindings {
            val m = Motion.of(f.samples, f.accel)
            return MotionFindings(m, Manoeuvres.suggest(m), Collapses.find(m, f.events))
        }
    }
}

/** Wave 7, 7.5 and 7.6: manoeuvres and collapse-like moments of one flight. */
@Composable
fun ManoeuvresScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var flight by remember { mutableStateOf<Flight?>(null) }
    var found by remember { mutableStateOf<MotionFindings?>(null) }
    var saved by remember { mutableStateOf(FlightManoeuvres()) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        val loaded = withContext(Dispatchers.IO) {
            FlightStore.load(context, id)?.takeIf { it.samples.size >= 2 }?.let { f ->
                Triple(f, MotionFindings.of(f), ManoeuvreStore.load(context, id))
            }
        }
        if (loaded == null) missing = true else { flight = loaded.first; found = loaded.second; saved = loaded.third }
    }
    val change: ((FlightManoeuvres) -> FlightManoeuvres) -> Unit = { ch ->
        saved = ch(saved) // shown at once; the file follows
        scope.launch { saved = withContext(Dispatchers.IO) { ManoeuvreStore.update(context, id, ch) } }
    }
    ManoeuvresContent(flight, found, saved, missing, onBack, change)
}

/** The layout, apart from loading and saving, so it can be checked without a phone. */
@Composable
fun ManoeuvresContent(
    flight: Flight?, found: MotionFindings?, saved: FlightManoeuvres, missing: Boolean, onBack: () -> Unit,
    change: ((FlightManoeuvres) -> FlightManoeuvres) -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState()
) {
    val c = LocalBento.current
    BackHandler(onBack = onBack)
    var cursor by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf<ManoeuvreType?>(null) }
    var removing by remember { mutableStateOf<ManoeuvreTag?>(null) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(flight?.let { formatDate(it.summary.startMs) } ?: tr("Debrief"), tr("Manoeuvres"), onBack)
        Spacer(Modifier.height(2.dp))
        if (missing) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This flight could not be opened."), c.tx) }
            WidePill(tr("Back"), onBack, strong = true)
            return@Column
        }
        val f = flight
        val fd = found
        if (f == null || fd == null) { Body(tr("Loading…"), c.mu); return@Column }
        val s = f.samples
        val t0 = s.first().t
        if (DemoFlights.isDemo(f.summary.id)) Body(tr("Sample flight. The motion, the collapse-like moments and the big ears are invented."), c.mu, 13.sp)

        val numbers = rememberNumbers(fd.motion, saved.tags)
        val open = remember(fd, saved) { Manoeuvres.open(fd.suggestions, saved) }

        // The chart: altitude above, g below, tags and suggestions marked; tap or drag to pick a moment.
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Altitude"), c.sky)
                    Spacer(Modifier.width(10.dp))
                    Kicker(if (fd.motion.hasG) tr("g felt") else tr("g not recorded"), c.warn)
                    Spacer(Modifier.weight(1f))
                    Kicker(tr("Tap to pick a moment"))
                }
                MotionChart(fd, saved.tags, open, cursor) { cursor = it }
                Row(Modifier.fillMaxWidth()) {
                    Kicker("00:00:00", modifier = Modifier.weight(1f))
                    Kicker(formatDuration((s.last().t - t0) / 1000))
                }
                val cur = cursor
                if (cur != null) {
                    val i = s.indexOfFirst { it.t >= cur }.let { if (it < 0) s.lastIndex else it }
                    val g = fd.motion.peakG[i]
                    val u = LocalUnits.current
                    Body(
                        "${clockSeconds(s[i].t)} · ${formatDuration((s[i].t - t0) / 1000)} in · ${u.alt(s[i].gpsAlt)} ${u.alt} · " +
                            "${u.climb(s[i].vario)} ${u.climb}" + (if (!g.isNaN()) " · ${Manoeuvres.fmt1(g)} g" else ""),
                        c.tx, 14.sp, FontWeight.SemiBold
                    )
                    if (adding == null) Pill(tr("Tag this moment"), { adding = ManoeuvreType.BIG_EARS }, strong = true)
                }
            }
        }

        val cur = cursor
        val type = adding
        if (cur != null && type != null) AddTag(type, { adding = it }, onCancel = { adding = null }) { t, seconds, note ->
            change { m -> m.copy(tags = m.tags + ManoeuvreTag(t, cur, cur + seconds * 1000L, note)) }
            adding = null
        }

        // Suggestions to confirm or remove.
        if (open.isNotEmpty()) BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(if (open.size == 1) tr("One suggestion · confirm or remove") else tr("{0} suggestions · confirm or remove", open.size), c.softTx)
                open.forEach { sg ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sg.type.label, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                            Kicker(clockTime(sg.startMs), c.softTx)
                        }
                        Body(sg.why + ".", c.tx, 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(tr("Confirm"), { change { m -> m.copy(tags = m.tags + sg.toTag()) } }, strong = true)
                            Pill(tr("Not this"), { change { m -> m.copy(dismissed = m.dismissed + sg.key) } }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                            Pill(tr("Show"), { cursor = sg.startMs }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                        }
                    }
                }
                Body(tr("Found from climb, turn rate and g · a guide, you decide"), c.softTx, 12.sp)
            }
        }

        // 7.6: collapse-like moments.
        CollapseTile(fd.collapses) { t -> cursor = t; adding = ManoeuvreType.ASYMMETRIC }

        // The log for this flight.
        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Logged on this flight"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                if (saved.tags.isEmpty()) Body(tr("Nothing logged yet. Confirm a suggestion, or pick a moment on the chart and tag it."), c.mu, 14.sp)
                saved.tags.forEach { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                            Kicker("${clockTime(t.startMs)} · ${formatDuration((t.startMs - t0) / 1000)} in")
                        }
                        numbers[t]?.let { Body(Manoeuvres.numbersLine(it), c.mu, 13.sp) }
                        if (t.note.isNotBlank() && t.type != ManoeuvreType.OTHER) Body(t.note, c.tx, 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(tr("Show"), { cursor = t.startMs }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                            Pill(tr("Remove"), { removing = t }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                        }
                    }
                }
            }
        }

        BTile(Modifier.fillMaxWidth()) {
            Toggle(tr("Part of an SIV course"), tr("Marked in the SIV log"), saved.sivCourse) { on -> change { m -> m.copy(sivCourse = on) } }
        }
        Spacer(Modifier.height(16.dp))
    }

    removing?.let { t ->
        BentoConfirm(
            title = tr("Remove {0}?", t.title.lowercase(Locale.UK)), text = tr("It comes off this flight's log. The flight itself is not changed."),
            confirm = tr("Remove"), dismiss = tr("Keep it"),
            onConfirm = { change { m -> m.copy(tags = m.tags - t) }; removing = null },
            onDismiss = { removing = null }
        )
    }
}

/** The numbers of each tag, worked out off the main thread. */
@Composable
private fun rememberNumbers(m: Motion, tags: List<ManoeuvreTag>): Map<ManoeuvreTag, ManoeuvreNumbers> {
    var out by remember(m) { mutableStateOf<Map<ManoeuvreTag, ManoeuvreNumbers>>(emptyMap()) }
    LaunchedEffect(m, tags) {
        out = withContext(Dispatchers.Default) { tags.associateWith { Manoeuvres.numbers(m, it) } }
    }
    return out
}

/** Pick a type, a length and (for Other) a note, then add the tag at the chosen moment. */
@Composable
private fun AddTag(type: ManoeuvreType, onType: (ManoeuvreType) -> Unit, onCancel: () -> Unit, onAdd: (ManoeuvreType, Int, String) -> Unit) {
    val c = LocalBento.current
    var seconds by remember { androidx.compose.runtime.mutableIntStateOf(10) }
    var note by remember { mutableStateOf("") }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Tag this moment"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Kicker(tr("What was it?"))
            ManoeuvreType.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> Choice(t.label, t == type, Modifier.weight(1f)) { onType(t) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Kicker(tr("How long"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 30, 60).forEach { n -> Choice("$n s", n == seconds, Modifier.weight(1f)) { seconds = n } }
            }
            BentoField(if (type == ManoeuvreType.OTHER) tr("What it was") else tr("Note (optional)"), note, { note = it.take(120) }, onTile = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { WidePill(tr("Add"), { onAdd(type, seconds, note.trim()) }, strong = true) }
                Box(Modifier.weight(1f)) { WidePill(tr("Cancel"), onCancel) }
            }
            if (type == ManoeuvreType.OTHER && note.isBlank()) Kicker(tr("Say what it was, so the log reads well"), c.mu)
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalBento.current
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.tx else c.bg)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (on) c.bg else c.tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
    }
}

/** Wave 7, 7.6: the collapse-like moments, each one factual line, with its confidence and "beta". */
@Composable
private fun CollapseTile(r: CollapseResult, onTag: (Long) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Collapse-like moments"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker("BETA", c.orange)
            }
            when {
                !r.recorded -> Body(Collapses.NOT_RECORDED, c.mu, 14.sp)
                r.moments.isEmpty() -> Body(tr("None found on this flight."), c.mu, 14.sp)
                else -> r.moments.forEach { m ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Body(Collapses.line(m, clockTime(m.tMs)), c.tx, 15.sp, FontWeight.Bold)
                        Body(Collapses.seen(m), c.mu, 13.sp)
                        Pill(tr("Show and tag it"), { onTag(m.tMs) }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
                    }
                }
            }
            // The whole caveat, wrapped: a one-line kicker cut it off.
            Body(Collapses.BETA, c.mu, 12.sp)
        }
    }
}

/** Altitude (top) and the g felt each second (bottom, 0 to 3 g with a 1 g line), tags as bands, suggestions dashed. */
@Composable
private fun MotionChart(fd: MotionFindings, tags: List<ManoeuvreTag>, open: List<ManoeuvreSuggestion>, cursor: Long?, onPick: (Long) -> Unit) {
    val c = LocalBento.current
    val s = fd.motion.samples
    val t0 = s.first().t
    val span = (s.last().t - t0).coerceAtLeast(1).toFloat()
    val step = (s.size / 600).coerceAtLeast(1)
    val alt = remember(fd) { s.filterIndexed { i, _ -> i % step == 0 }.map { it.t to it.gpsAlt.toFloat() } }
    // Highest and lowest g of each drawn step, so a one-second spike is never thinned away.
    val g = remember(fd) {
        val m = fd.motion
        (s.indices step step).map { i ->
            val r = i until minOf(s.size, i + step)
            val hi = r.map { m.peakG[it] }.filter { !it.isNaN() }.maxOrNull()
            val lo = r.map { m.minG[it] }.filter { !it.isNaN() }.minOrNull()
            Triple(s[i].t, hi?.toFloat(), lo?.toFloat())
        }
    }
    val lo = alt.minOf { it.second }
    val hi = alt.maxOf { it.second }
    val aSpan = (hi - lo).takeIf { it > 1f } ?: 1f
    val pick = { x: Float, w: Float -> onPick(t0 + ((x / w).coerceIn(0f, 1f) * span).toLong()) }
    Canvas(
        Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = tr("Altitude and g through the flight, with the manoeuvres marked") }
            .pointerInput(fd) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
            .pointerInput(fd) { detectHorizontalDragGestures { ch, _ -> pick(ch.position.x, size.width.toFloat()) } }
    ) {
        val w = size.width
        val top = size.height * 0.58f
        val gTop = top + 8.dp.toPx()
        val gH = size.height - gTop
        fun x(t: Long) = w * (t - t0) / span
        fun gy(v: Float) = gTop + gH * (1f - (v / 3f).coerceIn(0f, 1f))
        // Tags: solid bands; open suggestions: dashed outlines.
        tags.forEach { t ->
            val x0 = x(t.startMs); val x1 = maxOf(x(t.endMs), x0 + 3.dp.toPx())
            drawRect(c.orange.copy(alpha = 0.22f), Offset(x0, 0f), Size(x1 - x0, size.height))
        }
        open.forEach { sg ->
            val x0 = x(sg.startMs); val x1 = maxOf(x(sg.endMs), x0 + 3.dp.toPx())
            drawRect(c.ok, Offset(x0, 0f), Size(x1 - x0, size.height),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
        }
        fd.collapses.moments.forEach { m ->
            val px = x(m.tMs)
            val p = Path().apply { moveTo(px, gTop + 2f); lineTo(px - 6.dp.toPx(), gTop - 9.dp.toPx()); lineTo(px + 6.dp.toPx(), gTop - 9.dp.toPx()); close() }
            drawPath(p, c.pulse)
        }
        // Altitude.
        val line = Path()
        alt.forEachIndexed { i, (t, a) ->
            val y = top - (a - lo) / aSpan * top * 0.9f
            if (i == 0) line.moveTo(x(t), y) else line.lineTo(x(t), y)
        }
        drawPath(line, c.sky, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
        // g: the 1 g line, then each step's range.
        drawLine(c.ln, Offset(0f, gy(1f)), Offset(w, gy(1f)), 1.dp.toPx())
        g.forEach { (t, h, l) ->
            if (h == null && l == null) return@forEach
            val px = x(t)
            drawLine(c.warn, Offset(px, gy(h ?: 1f)), Offset(px, gy(l ?: (h ?: 1f))), maxOf(1.5.dp.toPx(), w / g.size), StrokeCap.Butt)
        }
        cursor?.let { cur -> drawLine(c.tx, Offset(x(cur), 0f), Offset(x(cur), size.height), 2.dp.toPx()) }
    }
}

private fun clockSeconds(ms: Long): String = SimpleDateFormat("HH:mm:ss", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))

/**
 * Wave 7, 7.5 and 7.6: the debrief's tile, "Manoeuvres and collapse-like moments", with counts; opens the flight's
 * manoeuvre screen. One call from [DebriefContent].
 */
@Composable
fun ManoeuvresDebriefTile(f: Flight, onOpen: () -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    var counts by remember(f) { mutableStateOf<Triple<Int, Int, CollapseResult>?>(null) }
    LaunchedEffect(f) {
        counts = withContext(Dispatchers.IO) {
            val fd = MotionFindings.of(f)
            val saved = ManoeuvreStore.load(context, f.summary.id)
            Triple(saved.tags.size, Manoeuvres.open(fd.suggestions, saved).size, fd.collapses)
        }
    }
    BTile(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tr("Manoeuvres and collapse-like moments"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                val n = counts
                val text = if (n == null) tr("Looking…") else {
                    val parts = ArrayList<String>()
                    parts += "${n.first} logged"
                    if (n.second > 0) parts += "${n.second} suggested"
                    parts += if (!n.third.recorded) tr("collapse-like moments not recorded")
                    else when (n.third.moments.size) { 0 -> tr("no collapse-like moments"); 1 -> tr("1 collapse-like moment"); else -> tr("{0} collapse-like moments", n.third.moments.size) }
                    parts.joinToString(" · ")
                }
                Body(text, c.mu, 14.sp)
                Kicker(tr("Beta · a guide, you decide"))
            }
            Spacer(Modifier.width(8.dp))
            Text("›", color = c.mu, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}
