package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Compare
import com.paraglidingatlas.garud.data.Readiness
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.ReadinessPart
import com.paraglidingatlas.garud.data.ReadinessResult
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.ReactionSession
import com.paraglidingatlas.garud.data.ReactionStats
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.median
import com.paraglidingatlas.garud.record.FlightRecorder
import com.paraglidingatlas.garud.record.StrapState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

private enum class Step { SLEEP, REACTION, BODY, RESULT }

/** Today's readiness score for the home tile, read from the saved checks; null when there is none today. */
@Composable
fun rememberReadinessToday(): Int? {
    val context = LocalContext.current
    val v by produceState<Int?>(null) {
        value = withContext(Dispatchers.IO) { Readiness.todayScore(ReadinessStore.load(context), System.currentTimeMillis()) }
    }
    return v
}

/** The readiness check: sleep, reaction test, resting pulse, then a score and one focus point. Each step can be skipped. */
@Composable
fun ReadinessScreen(strap: StrapState, hr: Int?, demo: Boolean, onBack: () -> Unit, onBreathe: () -> Unit, onStrap: () -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    // Earlier checks, read off the main thread; the steps start once they are in (a moment).
    val loaded by produceState<List<ReadinessCheck>?>(null) { value = withContext(Dispatchers.IO) { ReadinessStore.load(context) } }
    val history = loaded ?: run { Box(Modifier.fillMaxSize().background(c.bg)); return }
    val startMs = remember { System.currentTimeMillis() }
    var step by remember { mutableStateOf(Step.SLEEP) }
    var check by remember { mutableStateOf(ReadinessCheck(startMs)) }

    val result = remember(step) { if (step == Step.RESULT) Readiness.result(check, history) else null }
    LaunchedEffect(result) {
        if (result != null && check.hasAnything) {
            val saved = check.copy(score = result.score)
            withContext(Dispatchers.IO) { ReadinessStore.add(context, saved) }
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState(), enabled = step != Step.REACTION)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(if (step == Step.RESULT) tr("Before launch") else tr("Before launch · step {0} of 3", step.ordinal + 1), tr("Readiness"), onBack)
        when (step) {
            Step.SLEEP -> {
                // Wave 6, 6.7: last night's sleep from a watch or ring, when linked
                HealthSleepOffer { h, app -> check = check.copy(sleepH = h, sleepSourceName = app); step = Step.REACTION }
                SleepStep(history.lastOrNull()?.sleepH ?: 7.0) { h, q ->
                    check = check.copy(sleepH = h, sleepQuality = q); step = Step.REACTION
                }
            }
            Step.REACTION -> ReactionStep { s ->
                if (s != null && s.medianMs != null) check = check.copy(reactionMs = s.medianMs, lapses = s.lapses, falseStarts = s.falseStarts)
                step = Step.BODY
            }
            Step.BODY -> {
                // Wave 6, 6.7: overnight variability and resting pulse from a watch or ring (its own baseline)
                HealthBodyOffer { n ->
                    check = check.copy(pulse = n.restingHr, rmssdMs = n.rmssdMs, sampleBody = false, bodySource = n.source, bodySourceName = n.appName)
                    step = Step.RESULT
                }
                BodyStep(strap, hr, demo, onStrap) { pulse, rmssd, sample ->
                    check = check.copy(pulse = pulse, rmssdMs = rmssd, sampleBody = sample); step = Step.RESULT
                }
            }
            Step.RESULT -> {
                // Pack B: the answer in three words, when flight form is shown.
                val showForm = com.paraglidingatlas.garud.data.Settings.state.collectAsState().value.showForm
                val form = remember(result) { result?.let { com.paraglidingatlas.garud.data.FlightForm.of(check.copy(score = it.score), history) } }
                ReadinessResultView(result!!, onBreathe, onBack, if (showForm && check.hasAnything) form else null)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------- step 1: sleep ----------

@Composable
internal fun SleepStep(startHours: Double, onNext: (Double?, Int?) -> Unit) {
    val c = LocalBento.current
    var hours by remember { mutableFloatStateOf(startHours.toFloat().coerceIn(3f, 11f)) }
    var touched by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(0) }
    BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(tr("Sleep last night"))
            ValueUnit(hoursText(hours), "h", 54.sp)
            Slider(
                value = hours, onValueChange = { hours = (it * 4).roundToInt() / 4f; touched = true },
                valueRange = 3f..11f, steps = 31,
                colors = SliderDefaults.colors(thumbColor = c.orange, activeTrackColor = c.orange, inactiveTrackColor = c.ln,
                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                modifier = Modifier.semantics { contentDescription = tr("Hours of sleep") }
            )
            Row { Kicker("3 h", modifier = Modifier.weight(1f)); Kicker("11 h") }
        }
    }
    BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(tr("How well did you sleep?"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { q ->
                    val on = q == quality
                    Box(
                        Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) c.orange else c.bg)
                            .clickable(role = Role.RadioButton) { quality = q }
                            .semantics { contentDescription = tr("Sleep quality {0} of 5", q) },
                        contentAlignment = Alignment.Center
                    ) { Text("$q", color = if (on) Color.White else c.tx, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
                }
            }
            Row { Kicker(tr("Poor"), modifier = Modifier.weight(1f)); Kicker(tr("Very good")) }
        }
    }
    WidePill(tr("Next"), { onNext(hours.toDouble(), quality.takeIf { it > 0 }) }, strong = true)
    WidePill(tr("Skip sleep"), { onNext(null, null) })
    if (!touched) Kicker(tr("Move the slider if the hours are not right."))
}

private fun hoursText(h: Float): String {
    val m = (h * 60).roundToInt()
    return String.format(Locale.UK, "%d:%02d", m / 60, m % 60)
}

// ---------- step 2: reaction test ----------

@Composable
private fun ReactionStep(onDone: (ReactionStats?) -> Unit) {
    val c = LocalBento.current
    var phase by remember { mutableIntStateOf(0) } // 0 intro, 1 running, 2 finished
    val session = remember { ReactionSession() }
    var lit by remember { mutableStateOf(false) }
    var leftMs by remember { mutableLongStateOf(com.paraglidingatlas.garud.data.Reaction.TEST_MS) }
    var last by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current

    if (phase == 1) {
        DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        LaunchedEffect(Unit) {
            withFrameMillis { session.start(it) }
            while (isActive && !session.done) {
                withFrameMillis { t ->
                    lit = session.update(t)
                    leftMs = session.remainingMs(t)
                }
            }
            phase = 2
        }
    }

    when (phase) {
        0 -> {
            BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kicker(tr("Reaction test · 60 seconds"))
                    Big(tr("Tap when it turns orange"), 30.sp)
                    Body(tr("The box turns orange at random moments. Tap it as fast as you can. Tapping too early counts as a false start."), c.mu, 15.sp)
                }
            }
            WidePill(tr("Start test"), { phase = 1 }, strong = true)
            WidePill(tr("Skip reactions"), { onDone(null) })
        }
        1 -> ReactionPad(lit, leftMs, session.reactions.size, last) { tMs ->
            when (session.tap(tMs)) {
                ReactionSession.Tap.HIT -> last = "${session.reactions.last()} ms"
                ReactionSession.Tap.FALSE_START -> last = tr("Too early")
                ReactionSession.Tap.IGNORED -> {}
            }
        }
        else -> {
            val s = session.stats()
            BTile(Modifier.fillMaxWidth(), pad = 18.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kicker(tr("Reaction test done"))
                    ValueUnit(s.medianMs?.toString() ?: "—", tr("ms median"), 54.sp)
                    Body(trn(s.falseStarts, "{0} reactions, {1} slower than half a second, {2} false start.", "{0} reactions, {1} slower than half a second, {2} false starts.", s.count, s.lapses, s.falseStarts), c.mu, 15.sp)
                }
            }
            WidePill(tr("Next"), { onDone(s) }, strong = true)
        }
    }
}

/** The big tap area of the reaction test. Times come from the touch event's own clock. */
@Composable
internal fun ReactionPad(lit: Boolean, leftMs: Long, count: Int, last: String?, onTap: (Long) -> Unit) {
    val c = LocalBento.current
    val tap by rememberUpdatedState(onTap)
    Box(
        Modifier.fillMaxWidth().height(440.dp).clip(RoundedCornerShape(26.dp))
            .background(if (lit) c.orange else c.tile)
            .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); tap(d.uptimeMillis) } }
            .semantics { contentDescription = if (lit) tr("Tap now") else tr("Wait for orange") },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Big(if (lit) tr("Tap!") else tr("Wait…"), 56.sp, if (lit) Color.White else c.tx)
            Spacer(Modifier.height(8.dp))
            Kicker(last ?: " ", if (lit) Color.White else if (last == tr("Too early")) c.warn else c.mu)
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(16.dp)) {
            Kicker(tr("{0} s left", (leftMs + 999) / 1000), if (lit) Color.White else c.mu, Modifier.weight(1f))
            Kicker(tr("{0} reactions", count), if (lit) Color.White else c.mu)
        }
    }
}

// ---------- step 3: resting pulse ----------

private const val BODY_MS = 60_000L

@Composable
private fun BodyStep(strap: StrapState, hr: Int?, demo: Boolean, onStrap: () -> Unit, onDone: (Int?, Int?, Boolean) -> Unit) {
    val c = LocalBento.current
    val connected = demo || strap is StrapState.Connected
    var running by remember { mutableStateOf(false) }
    var leftS by remember { mutableIntStateOf((BODY_MS / 1000).toInt()) }
    var notice by remember { mutableStateOf<String?>(null) }
    val demoPulse = if (demo) rememberDemoGround().pulse else null
    val pulseNow by rememberUpdatedState(if (demo) demoPulse else hr)
    val view = LocalView.current

    if (running) {
        DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        LaunchedEffect(Unit) {
            val pulses = ArrayList<Double>()
            val rr = ArrayList<Int>()
            val listen = if (demo) null else launch { FlightRecorder.beats.collect { rr.addAll(it) } }
            val end = System.currentTimeMillis() + BODY_MS
            while (System.currentTimeMillis() < end) {
                pulseNow?.let { pulses.add(it.toDouble()) }
                leftS = ((end - System.currentTimeMillis() + 999) / 1000).toInt()
                delay(1000)
            }
            listen?.cancel()
            running = false
            val pulse = median(pulses)?.roundToInt()
            if (pulse == null) { notice = tr("No pulse came from the strap. Check it is on and try again, or skip."); return@LaunchedEffect }
            // Demo mode: variability is invented and the check is marked sample.
            val rmssd = if (demo) Random.nextInt(44, 62) else Stats.rmssd(rr)
            onDone(pulse, rmssd, demo)
        }
    }

    BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(if (demo) tr("Resting pulse · demo strap, sample") else tr("Resting pulse · 60 seconds"), Color(0xFF9BA3AF))
            when {
                running -> {
                    Big(tr("Sit still, breathe normally"), 26.sp, Color.White)
                    Row(verticalAlignment = Alignment.Bottom) {
                        ValueUnit(pulseNow?.toString() ?: "—", "bpm", 56.sp, c.pulse, Color(0xFF9BA3AF))
                        Spacer(Modifier.weight(1f))
                        Big("$leftS s", 28.sp, Color.White)
                    }
                    Ecg(pulseNow, c.pulse, Modifier.fillMaxWidth().height(30.dp))
                }
                connected -> {
                    Big(tr("Sit down and keep still for a minute"), 26.sp, Color.White)
                    Body(tr("The strap measures your resting pulse and the variability between beats."), Color(0xFFC9CED6), 14.sp)
                }
                else -> {
                    Big(tr("No strap connected"), 26.sp, Color.White)
                    Body(tr("Put the strap on and connect it, or skip this part."), Color(0xFFC9CED6), 14.sp)
                }
            }
        }
    }
    notice?.let { Body(it, c.orange, 14.sp) }
    if (!running) {
        if (connected) WidePill(tr("Start"), { notice = null; leftS = 60; running = true }, strong = true)
        else WidePill(tr("Connect strap"), onStrap, strong = true)
        WidePill(tr("Skip pulse"), { onDone(null, null, false) })
    } else WidePill(tr("Stop and skip"), { running = false; onDone(null, null, false) })
}

// ---------- step 4: result ----------

@Composable
internal fun ReadinessResultView(r: ReadinessResult, onBreathe: () -> Unit, onDone: () -> Unit, form: com.paraglidingatlas.garud.data.FormToday? = null) {
    val c = LocalBento.current
    val confidence = tr("Confidence {0}", r.baseline.confidence.label) +
        (Readiness.buildingText(r.baseline)?.let { " · $it" } ?: tr(" · from your last {0} checks", minOf(r.baseline.checks, Readiness.WINDOW)))
    if (form != null) FormCard(form, {}, startOpen = true)
    else BTile(Modifier.fillMaxWidth(), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(tr("Readiness today"), Color(0xFF9BA3AF))
                Spacer(Modifier.height(6.dp))
                Big(
                    when {
                        r.score == null -> tr("Nothing measured")
                        r.parts.any { it.compare == Compare.WORSE } -> tr("Take it easy")
                        else -> tr("Nothing off today") // Pack B: never "go"
                    }, 28.sp, Color.White
                )
                Spacer(Modifier.height(6.dp))
                Body(if (r.score == null) tr("Every part was skipped, so nothing was saved.") else confidence, Color(0xFFC9CED6), 13.sp)
            }
            Ring(r.score, 108.dp, c.lime, Color(0x1AFFFFFF), Color.White)
        }
    }
    if (r.score != null) {
        BTile(Modifier.fillMaxWidth(), bg = c.soft, fg = c.tx, pad = 18.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kicker(tr("Focus for today"), c.softTx)
                Big(r.focus, 24.sp, c.tx)
            }
        }
        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Kicker(tr("Compared with your usual"))
                ReadinessPart.entries.forEach { part ->
                    val p = r.parts.firstOrNull { it.part == part }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(part.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, color = c.tx)
                            Kicker(p?.detail ?: tr("Skipped"))
                        }
                        Spacer(Modifier.width(8.dp))
                        if (p != null) CompareChip(p.compare)
                    }
                }
            }
        }
    }
    val breathe = r.focus == Readiness.FOCUS_BREATHE
    WidePill(tr("Breathing routine"), onBreathe, strong = breathe)
    WidePill(tr("Done"), onDone, strong = !breathe)
    Body(tr("Compared only with your own earlier checks. A guide for the day, not a medical test."), c.mu, 12.sp)
}

@Composable
private fun CompareChip(v: Compare) {
    val c = LocalBento.current
    val col = when (v) { Compare.BETTER -> c.ok; Compare.USUAL -> c.mu; Compare.WORSE -> c.warn }
    Text(
        when (v) { Compare.BETTER -> tr("Better"); Compare.USUAL -> tr("Usual"); Compare.WORSE -> tr("Worse") },
        color = col, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight, textAlign = TextAlign.Center,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp)
    )
}
