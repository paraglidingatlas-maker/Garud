package com.paraglidingatlas.garud.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.BreathFrame
import com.paraglidingatlas.garud.data.BreathingTimer
import com.paraglidingatlas.garud.record.StrapState
import kotlinx.coroutines.isActive
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** Choices kept on the phone under their own keys: minutes, tick sound, vibration. */
private const val K_MIN = "breath.minutes"
private const val K_SOUND = "breath.sound"
private const val K_BUZZ = "breath.vibrate"

/** Paced breathing before launch: 4 in, 4 hold, 6 out, with a growing and shrinking circle. */
@Composable
fun BreathingScreen(strap: StrapState, hr: Int?, demo: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val c = LocalBento.current
    val prefs = remember { context.getSharedPreferences("garud", Context.MODE_PRIVATE) }
    var minutes by remember { mutableIntStateOf(prefs.getInt(K_MIN, 3).takeIf { it in BreathingTimer.CHOICES } ?: 3) }
    var sound by remember { mutableStateOf(prefs.getBoolean(K_SOUND, true)) }
    var buzz by remember { mutableStateOf(prefs.getBoolean(K_BUZZ, true)) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var startPulse by remember { mutableStateOf<Int?>(null) }
    var endPulse by remember { mutableStateOf<Int?>(null) }

    val demoPulse = if (demo) rememberBreathingDemoPulse(running || finished, elapsed) else null
    val pulse = if (demo) demoPulse else if (strap is StrapState.Connected) hr else null
    val pulseNow by rememberUpdatedState(pulse)
    val timer = remember(minutes) { BreathingTimer(minutes) }
    val view = LocalView.current
    val soundOn by rememberUpdatedState(sound)
    val buzzOn by rememberUpdatedState(buzz)

    if (running) {
        DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 20) }.getOrNull() }
        DisposableEffect(tone) { onDispose { tone?.release() } }
        LaunchedEffect(Unit) {
            val t0 = SystemClock.elapsedRealtime()
            var prev = -1L
            startPulse = null
            while (isActive) {
                androidx.compose.runtime.withFrameMillis { }
                val e = SystemClock.elapsedRealtime() - t0
                elapsed = e
                // The pulse at the start: the first reading in the first 10 seconds.
                if (startPulse == null && e < 10_000) startPulse = pulseNow
                if (prev >= 0 && timer.phaseChanged(prev, e)) {
                    if (soundOn) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 40)
                    if (buzzOn) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                prev = e
                if (e >= timer.totalMs) {
                    endPulse = pulseNow
                    running = false
                    finished = true
                    com.paraglidingatlas.garud.game.ActivityStore.log(context, com.paraglidingatlas.garud.game.ActivityKind.BREATHING_DONE) // G0, E3
                    break
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(tr("Calm down · 4 in, 4 hold, 6 out"), tr("Breathing"), onBack)
        BreathingCircle(
            frame = if (running || finished) timer.at(elapsed) else null,
            pulse = pulse, startPulse = startPulse, endPulse = endPulse, demo = demo, finished = finished
        )
        if (running) {
            WidePill(tr("Stop"), {
                running = false; endPulse = pulseNow; finished = true
            })
        } else {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Kicker(tr("How long"))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
                        BreathingTimer.CHOICES.forEach { m ->
                            val on = m == minutes
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                                    .clickable(role = Role.RadioButton) { minutes = m; prefs.edit().putInt(K_MIN, m).apply() }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("$m min", color = if (on) c.bg else c.mu, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
                        }
                    }
                    Toggle(tr("Tick sound"), tr("A soft tick at each change"), sound) { sound = it; prefs.edit().putBoolean(K_SOUND, it).apply() }
                    Toggle(tr("Vibration"), tr("A short buzz at each change"), buzz) { buzz = it; prefs.edit().putBoolean(K_BUZZ, it).apply() }
                }
            }
            WidePill(if (finished) tr("Again") else tr("Start"), {
                finished = false; elapsed = 0; endPulse = null; startPulse = null; running = true
            }, strong = true)
            if (!demo && strap !is StrapState.Connected) Kicker(tr("Connect a strap to see your pulse before and after."))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** The circle, phase word and count. [frame] null shows the screen before starting. */
@Composable
internal fun BreathingCircle(frame: BreathFrame?, pulse: Int?, startPulse: Int?, endPulse: Int?, demo: Boolean, finished: Boolean) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth().height(420.dp), bg = c.hero, fg = c.heroTx, pad = 18.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(
                    when {
                        finished -> tr("Done")
                        frame == null -> tr("Ready when you are")
                        else -> tr("Breath {0} · {1} left", frame.round, clock(frame.remainingMs))
                    }, Color(0xFF9BA3AF), Modifier.weight(1f)
                )
                if (pulse != null) Kicker(tr("{0} bpm", pulse) + if (demo) " · sample" else "", c.pulse)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val scale = frame?.takeIf { !finished }?.scale ?: BreathingTimer.SMALL
                val sky = c.sky
                Canvas(Modifier.size(260.dp).semantics { contentDescription = frame?.phase?.word ?: tr("Breathing circle") }) {
                    val r = size.minDimension / 2
                    drawCircle(Color(0x22FFFFFF), r, style = Stroke(2.dp.toPx()))
                    drawCircle(sky.copy(alpha = 0.22f), r * scale)
                    drawCircle(sky.copy(alpha = 0.55f), r * scale, style = Stroke(3.dp.toPx()))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        finished -> {
                            Big(tr("Well done"), 30.sp, Color.White)
                            if (startPulse != null && endPulse != null) {
                                Spacer(Modifier.height(6.dp))
                                Body(tr("Pulse {0} → {1} bpm", startPulse, endPulse), Color(0xFFC9CED6), 16.sp, FontWeight.Bold)
                            }
                        }
                        frame == null -> {
                            Big("4 · 4 · 6", 40.sp, Color.White)
                            Kicker(tr("in · hold · out"), Color(0xFF9BA3AF))
                        }
                        else -> {
                            Big(frame.phase.word, 30.sp, Color.White)
                            Big("${frame.count}", 64.sp, c.sky)
                        }
                    }
                }
            }
            if (startPulse != null && !finished) Kicker(tr("Pulse at start {0} bpm", startPulse), Color(0xFF9BA3AF))
        }
    }
}

private fun clock(ms: Long): String {
    val s = ((ms + 999) / 1000).toInt()
    return String.format(Locale.UK, "%d:%02d", s / 60, s % 60)
}

/** Demo mode: an invented pulse that settles a little while breathing, so the before and after can be seen. */
@Composable
private fun rememberBreathingDemoPulse(running: Boolean, elapsedMs: Long): Int {
    val g = rememberDemoGround().pulse
    val drop = if (running) (elapsedMs / 20_000).toInt().coerceAtMost(8) else 0
    return g + 10 - drop
}
