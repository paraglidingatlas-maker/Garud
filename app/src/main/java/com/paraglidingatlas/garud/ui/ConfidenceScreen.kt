package com.paraglidingatlas.garud.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.ConfidenceTrend
import com.paraglidingatlas.garud.data.DemoMode
import com.paraglidingatlas.garud.data.FeelMetric
import com.paraglidingatlas.garud.data.FeelTrend
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightFeel
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.ScarePlan
import com.paraglidingatlas.garud.data.ScarePlans
import com.paraglidingatlas.garud.data.ScareStore
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.Stress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

// Wave 7, 7.3: fear and confidence trend, and the return-after-a-scare plan.

/** Per flight: the files' stamp and what was worked out from them, so a flight is read once until it changes. */
private val feelCache = ConcurrentHashMap<String, Pair<Long, FlightFeel>>()

private fun stamp(dir: File): Long = listOf(FlightFiles.SUMMARY, FlightFiles.NOTES, FlightFiles.SAMPLES, FlightFiles.EVENTS, FlightFiles.CUT)
    .sumOf { File(dir, it).let { f -> if (f.exists()) f.lastModified() * 31 + f.length() else 0L } }

/**
 * The ratings and pulse of every real flight, oldest first. Reads files (the samples only of flights with pulse):
 * call on IO, never in composition.
 */
internal fun loadFeels(context: Context): List<FlightFeel> {
    val p = Settings.state.value
    val year = Calendar.getInstance().get(Calendar.YEAR)
    val root = File(context.filesDir, "flights")
    val entries = LogbookIndex.load(context).filter { !it.sample }
    // Each flight's resting pulse (that morning's check, else the one in settings), for the launch pulse trend.
    val checks = runCatching { ReadinessStore.load(context) }.getOrDefault(emptyList())
    feelCache.keys.retainAll(entries.map { it.id }.toSet())
    return entries.mapNotNull { e ->
        val dir = File(root, e.id)
        val st = stamp(dir)
        feelCache[e.id]?.takeIf { it.first == st }?.second ?: runCatching {
            val rating = FlightFiles.readNotes(dir).rating
            var launch: Double? = null
            var rough: Double? = null
            if (e.avgHr != null) FlightStore.load(context, e.id)?.takeIf { it.samples.isNotEmpty() }?.let { f ->
                ConfidenceTrend.takeOffT(f.samples, f.events)?.let { launch = ConfidenceTrend.launchPulse(f.samples, it) }
                rough = Stress.analyse(f, p.restingHr, p.maxHr, p.birthYear, year)?.let { ConfidenceTrend.roughAirPulse(it.moments) }
            }
            FlightFeel(e.id, e.startMs, rating, launch, rough, e.site)
        }.getOrNull()?.also { feelCache[e.id] = st to it }
            ?.let { it.copy(restingHr = ConfidenceTrend.restingFor(it.startMs, checks, p.restingHr)) }
    }.filter { it.rating != null || it.launchHr != null || it.roughHr != null }.sortedBy { it.startMs }
}

@Composable
fun ConfidenceScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val demo by DemoMode.on.collectAsStateWithLifecycle()
    val prefs by Settings.state.collectAsStateWithLifecycle()
    var feels by remember { mutableStateOf<List<FlightFeel>?>(null) }
    val plans by ScareStore.plans.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        feels = withContext(Dispatchers.IO) {
            ScareStore.load(context)
            runCatching { loadFeels(context) }.getOrDefault(emptyList())
        }
    }
    ConfidenceContent(
        feels = feels, plan = plans?.let { ScarePlans.current(it) }, demo = demo, restingHr = prefs.restingHr,
        nowMs = remember { System.currentTimeMillis() }, onBack = onBack, onOpen = onOpen,
        onPlan = { p -> scope.launch(Dispatchers.IO) { ScareStore.update(context) { ScarePlans.update(it, p) } } },
        onRemovePlan = { p -> scope.launch(Dispatchers.IO) { ScareStore.update(context) { ScarePlans.unmark(it, p.flightId) } } }
    )
}

/** The layout, apart from loading, so it can be checked without a phone. [feels] null while loading. */
@Composable
fun ConfidenceContent(
    feels: List<FlightFeel>?, plan: ScarePlan?, demo: Boolean, restingHr: Int?, nowMs: Long,
    onBack: () -> Unit, onOpen: (String) -> Unit, onPlan: (ScarePlan) -> Unit = {}, onRemovePlan: (ScarePlan) -> Unit = {}
) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Fear and confidence"), tr("Confidence"), onBack)
        Spacer(Modifier.height(2.dp))
        if (feels == null) { Body(tr("Loading…"), c.mu); return@Column }
        val real = ConfidenceTrend.real(feels)
        val rated = real.count { it.rating != null }
        // Demo mode with too few real flights: invented flights show what the screen looks like.
        val sample = demo && rated < ConfidenceTrend.MIN_FLIGHTS
        val shown = remember(real, sample, nowMs) { if (sample) ConfidenceTrend.sampleFeels(nowMs) else real }
        fun trend(m: FeelMetric) = if (sample) ConfidenceTrend.sampleTrend(shown, m) else ConfidenceTrend.trend(shown, m)

        if (plan != null) ScarePlanCard(plan, real, onPlan, onRemovePlan)

        BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Kicker(tr("Over your flights"), Color(0xFF9BA3AF), Modifier.weight(1f))
                    Tag("BETA", c.orange)
                    if (sample) { Spacer(Modifier.width(6.dp)); Tag("SAMPLE", c.lime) }
                }
                val main = trend(FeelMetric.CONFIDENCE)
                Big(main?.text ?: tr("Not enough flights yet"), 26.sp, Color.White)
                Body(main?.confidenceText ?: ConfidenceTrend.notYet(shown, FeelMetric.CONFIDENCE), Color(0xFFC9CED6), 14.sp)
                Body(tr("A guide, you decide. Sample flights do not count."), Color(0xFF9BA3AF), 13.sp)
            }
        }
        if (sample) Body(tr("Sample data: invented flights, to show the screen. Rate your flights after landing to see your own."), c.mu, 13.sp)

        BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("Trends"))
                for (m in listOf(FeelMetric.STRESS, FeelMetric.FATIGUE, FeelMetric.LAUNCH_PULSE, FeelMetric.ROUGH_PULSE)) {
                    TrendRow(trend(m), m, shown, if (m == FeelMetric.LAUNCH_PULSE && !sample) restingLine(shown, restingHr) else null)
                }
                Body(tr("{0} Pulse at launch is read over your resting pulse that day when it is known.", ConfidenceTrend.CONFOUNDERS), c.mu, 12.sp)
                Body(tr("Nothing is said from fewer than {0} flights. Ratings: your last {1} rated flights. ", ConfidenceTrend.MIN_FLIGHTS, ConfidenceTrend.RATING_WINDOW) +
                    tr("Pulse: your last {0} flights with a strap.", ConfidenceTrend.PULSE_WINDOW), c.mu, 12.sp)
            }
        }

        var picked by remember(shown) { mutableStateOf<Int?>(null) }
        FeelChart(tr("How it felt"), "1 to 5", shown,
            listOf(FeelMetric.CONFIDENCE to c.ok, FeelMetric.STRESS to c.pulse, FeelMetric.FATIGUE to c.sky), picked) { picked = it }
        FeelChart(tr("Pulse"), "bpm", shown,
            listOf(FeelMetric.LAUNCH_PULSE to c.orange, FeelMetric.ROUGH_PULSE to c.pulse), picked) { picked = it }
        picked?.let { i -> shown.getOrNull(i) }?.let { f -> PickedFlight(f, !sample, onOpen) }

        if (plan == null) BTile(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("Return after a scare"))
                Body(tr("Had a scare? Open the flight's debrief and tap “I had a scare”. A step-by-step plan back to your normal flying shows here."), c.tx, 14.sp)
            }
        }

        if (!sample && real.isNotEmpty()) {
            Text(tr("Recent flights"), color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Column(Modifier.clip(RoundedCornerShape(22.dp)).background(c.tile)) {
                real.takeLast(10).reversed().forEachIndexed { i, f ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                    FeelRow(f) { onOpen(f.id) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun restingLine(feels: List<FlightFeel>, restingHr: Int?): String? {
    val last = feels.lastOrNull { it.launchHr != null } ?: return null
    return ConfidenceTrend.aboveResting(last.launchHr, last.restingHr?.roundToInt() ?: restingHr)?.let { tr("Last flight: {0} bpm over your resting pulse", it.coerceAtLeast(0)) }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable
private fun TrendRow(t: FeelTrend?, m: FeelMetric, feels: List<FlightFeel>, extra: String?) {
    val c = LocalBento.current
    Column {
        Text(t?.text ?: ConfidenceTrend.notYet(feels, m), color = if (t != null) c.tx else c.mu, fontSize = 16.sp,
            fontWeight = if (t != null) FontWeight.ExtraBold else FontWeight.SemiBold, fontFamily = InterTight)
        if (t != null) Kicker(t.confidenceText)
        if (extra != null) Kicker(extra)
    }
}

/**
 * Lines over the flights, oldest left, on one scale per chart. Tap to pick the nearest flight. Lines with fewer
 * than two values are left out.
 */
@Composable
private fun FeelChart(
    title: String, unit: String, feels: List<FlightFeel>, lines: List<Pair<FeelMetric, Color>>,
    picked: Int?, onPick: (Int) -> Unit
) {
    val c = LocalBento.current
    val used = lines.filter { (m, _) -> feels.count { ConfidenceTrend.value(it, m) != null } >= 2 }
    val ratings = lines.none { it.first.pulse }
    BTile(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, modifier = Modifier.weight(1f))
                Kicker(unit)
            }
            if (used.isEmpty() || feels.size < 2) {
                Body(if (ratings) tr("No rated flights yet. Rate a flight on its debrief.") else tr("No flights with a chest strap yet."), c.mu, 14.sp)
                return@Column
            }
            val all = used.flatMap { (m, _) -> feels.mapNotNull { ConfidenceTrend.value(it, m) } }
            val lo = if (ratings) 1.0 else all.min() - 3
            val hi = if (ratings) 5.0 else all.max() + 3
            val span = (hi - lo).coerceAtLeast(1.0)
            val n = feels.size
            // A minimal scale: the top and bottom values of the chart.
            Row {
                Column(Modifier.height(130.dp).padding(vertical = 4.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                    Kicker(hi.roundToInt().toString())
                    Kicker(lo.roundToInt().toString())
                }
                Spacer(Modifier.width(6.dp))
                Canvas(
                    Modifier.weight(1f).height(130.dp).padding(vertical = 4.dp)
                        .semantics { contentDescription = tr("{0} over your last {1} flights. Tap a flight to see it.", title, n) }
                        .pointerInput(n) {
                            detectTapGestures { o -> onPick(((o.x / size.width) * (n - 1)).roundToInt().coerceIn(0, n - 1)) }
                        }
                ) {
                    fun x(i: Int) = size.width * i / (n - 1)
                    fun y(v: Double) = (size.height - (v - lo) / span * size.height).toFloat()
                    drawLine(c.ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    picked?.let { drawLine(c.mu.copy(alpha = 0.5f), Offset(x(it), 0f), Offset(x(it), size.height), 1.5.dp.toPx(), StrokeCap.Round) }
                    for ((m, color) in used) {
                        val path = Path()
                        var down = false
                        feels.forEachIndexed { i, f ->
                            val v = ConfidenceTrend.value(f, m) ?: return@forEachIndexed
                            if (down) path.lineTo(x(i), y(v)) else { path.moveTo(x(i), y(v)); down = true }
                            drawCircle(color, 3.dp.toPx(), Offset(x(i), y(v)))
                        }
                        drawPath(path, color, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((m, color) in used) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(5.dp))
                    Kicker(m.label)
                }
            }
        }
    }
}

@Composable
private fun PickedFlight(f: FlightFeel, canOpen: Boolean, onOpen: (String) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, onClick = if (canOpen) ({ onOpen(f.id) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(listOf(formatDate(f.startMs), f.site).filter { it.isNotBlank() }.joinToString(" · "), c.softTx)
                Body(feelLine(f), c.tx, 15.sp, FontWeight.Bold)
            }
            if (canOpen) Text("›", color = c.softTx, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun feelLine(f: FlightFeel): String = listOfNotNull(
    f.rating?.let { tr("confidence {0}, stress {1}, fatigue {2}", it.confidence, it.stress, it.fatigue) },
    f.launchHr?.let { tr("launch {0} bpm", it.roundToInt()) },
    f.roughHr?.let { tr("rough air {0} bpm", it.roundToInt()) }
).joinToString(" · ").replaceFirstChar { it.uppercase() }.ifEmpty { tr("Not rated") }

@Composable
private fun FeelRow(f: FlightFeel, onClick: () -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(listOf(formatDate(f.startMs), f.site).filter { it.isNotBlank() }.joinToString(" · "), color = c.tx, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1)
            Kicker(feelLine(f))
        }
        Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

/** The step-by-step plan after a scare, with ticks and dates. */
@Composable
private fun ScarePlanCard(plan: ScarePlan, real: List<FlightFeel>, onPlan: (ScarePlan) -> Unit, onRemove: (ScarePlan) -> Unit) {
    val c = LocalBento.current
    var confirm by remember { mutableStateOf(false) }
    val finished = ScarePlans.finished(plan)
    val ba = remember(plan, real) { ScarePlans.beforeAfter(plan, real) }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(tr("Return after a scare · flight of {0}", dayText(plan.flightMs)))
            Text(if (finished) tr("All steps done") else ScarePlans.progressText(plan), color = c.tx, fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.bg)) {
                Box(Modifier.fillMaxWidth(ScarePlans.progress(plan) / ScarePlans.STEPS.size.toFloat()).height(8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(c.ok))
            }
            Body(ScarePlans.INTRO, c.mu, 14.sp)
            ScarePlans.STEPS.forEach { step ->
                val day = plan.done[step.id]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Checkbox) { onPlan(ScarePlans.tick(plan, step.id, if (day == null) todayStart() else null)) }
                        .semantics { contentDescription = "${step.title}, ${if (day != null) tr("done") else tr("not done")}" }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (day != null) c.ok else c.bg)
                            .then(if (day == null) Modifier.border(1.5.dp, c.ln, RoundedCornerShape(9.dp)) else Modifier),
                        contentAlignment = Alignment.Center
                    ) { if (day != null) Text("✓", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(step.title, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                        Body(step.detail, c.mu, 13.sp)
                        if (step.id == "normal" && day == null) Body(ScarePlans.compareText(ba, false), c.softTx, 13.sp, FontWeight.SemiBold)
                        if (day != null) Kicker(tr("Done {0}", dayText(day)), c.softTx)
                    }
                }
            }
            if (finished) {
                Text(tr("Before and after"), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                Body(ScarePlans.compareText(ba, true), c.tx, 14.sp)
            }
            ScarePlans.nearText(ba)?.let { Body(it, c.softTx, 14.sp, FontWeight.SemiBold) }
            Pill(tr("Remove this plan"), { confirm = true }, Modifier.border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        }
    }
    if (confirm) BentoConfirm(
        tr("Remove the plan?"), tr("The scare mark and the ticked steps are removed. The flight stays in your logbook."),
        tr("Remove plan"), tr("Keep it"), { confirm = false; onRemove(plan) }, { confirm = false }
    )
}

private fun todayStart(): Long = Gear.parseDate(Gear.formatDate(System.currentTimeMillis())) ?: System.currentTimeMillis()

/**
 * Wave 7, 7.3: one line on the debrief: "I had a scare on this flight", or the plan's progress once marked.
 * Marking opens the plan ([onOpenPlan], the confidence screen); so does tapping the progress.
 */
@Composable
fun ScareLine(flight: Flight, onOpenPlan: () -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    val plans by ScareStore.plans.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (!preview && plans == null) withContext(Dispatchers.IO) { ScareStore.load(context) } }
    val all = plans ?: if (preview) emptyList() else return
    val id = flight.summary.id
    val plan = ScarePlans.forFlight(all, id)
    if (plan == null) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, c.ln, RoundedCornerShape(18.dp))
                .clickable(role = Role.Button) {
                    if (!preview) scope.launch {
                        withContext(Dispatchers.IO) { ScareStore.update(context) { ScarePlans.mark(it, id, flight.summary.startMs, System.currentTimeMillis()) } }
                        onOpenPlan()
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("I had a scare on this flight"), color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
                Kicker(tr("Opens a step-by-step plan back to your normal flying"))
            }
            Text("›", color = c.mu, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, onClick = onOpenPlan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Kicker(tr("Return after a scare"), c.softTx)
                    Body(if (ScarePlans.finished(plan)) tr("All steps done") else ScarePlans.progressText(plan), c.tx, 16.sp, FontWeight.Bold)
                }
                Text("›", color = c.softTx, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** "21 Dec 2026": the app's way of writing a day (the stored and typed dates stay yyyy-mm-dd). */
internal fun dayText(ms: Long): String = java.text.SimpleDateFormat("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(java.util.Date(ms))
