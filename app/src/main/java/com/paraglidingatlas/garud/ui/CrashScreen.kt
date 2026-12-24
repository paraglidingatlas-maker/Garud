package com.paraglidingatlas.garud.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.CrashPhase
import com.paraglidingatlas.garud.data.CrashState
import com.paraglidingatlas.garud.data.Live
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.record.CrashAlarm
import com.paraglidingatlas.garud.record.CrashWatch
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Wave 3, S3 (beta): shown over everything while a crash countdown or alert is on (see MainActivity). During the
 * countdown: a huge number and one huge "I'm OK". After it: where the online alert stands, the SOS text to the
 * contact ready to send (Garud cannot send texts itself), share and call, and "I'm OK". Red only here and on SOS.
 */
@Composable
fun CrashScreen(state: CrashState) {
    val context = LocalContext.current
    val contact by Sos.contact.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.phase) {
        while (true) { now = System.currentTimeMillis(); delay(250) }
    }
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val sig = state.signal
    val message = remember(sig, state.test) {
        Sos.message(sig?.lat, sig?.lon, sig?.alt, System.currentTimeMillis(), null, test = state.test) +
            "\nGarud detected a likely crash."
    }
    CrashContent(
        state = state, nowMs = now, contactName = contact?.name?.ifBlank { contact?.number },
        onOk = { CrashWatch.imOk(context) },
        onText = { contact?.let { if (!SosActions.text(context, it.number, message)) SosActions.share(context, message) } },
        onShare = { SosActions.share(context, message) },
        onCall = { SosActions.dial(context) }
    )
}

/** The crash screen's layout, apart from the app's state, so it can be checked without a phone. */
@Composable
fun CrashContent(
    state: CrashState, nowMs: Long, contactName: String?,
    onOk: () -> Unit, onText: () -> Unit, onShare: () -> Unit, onCall: () -> Unit
) {
    val white = Color.White
    val faint = Color.White.copy(alpha = 0.82f)
    if (state.phase == CrashPhase.COUNTDOWN) {
        val left = ((state.endMs - nowMs + 999) / 1000).coerceAtLeast(0)
        Column(
            Modifier.fillMaxSize().background(SosRed).padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Heading(state.test)
            Spacer(Modifier.weight(1f))
            Text(left.toString(), color = white, fontSize = 170.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.semantics { contentDescription = "$left seconds to the alert" })
            Text("seconds to the alert", color = faint, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Spacer(Modifier.height(14.dp))
            Body("Your phone felt a hard impact and has been still since. If you are fine, tap I'm OK.", white, 17.sp, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            OkButton(onOk, 170)
        }
        return
    }
    Column(
        Modifier.fillMaxSize().background(SosRed).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Heading(state.test)
        Text("Crash alert", color = white, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Body(CrashWatch.alertLine(state), white, 17.sp, FontWeight.Bold)
        val sig = state.signal
        if (sig?.lat != null && sig.lon != null) {
            Body(String.format(Locale.US, "Position %.5f, %.5f", sig.lat, sig.lon) +
                (sig.alt?.let { ", ${Math.round(it)} m" } ?: ""), faint, 15.sp)
        }
        OkButton(onOk, 120)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (state.test) "SOS text (TEST ONLY)" else "SOS text", color = SosRed, fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            if (contactName != null) {
                HoldButton("Hold to text $contactName", holdMs = 1500, fill = SosRed, onDone = onText)
            } else {
                Body("No emergency contact saved. Share the position with any app, or call 112.", Color(0xFF121418), 15.sp, FontWeight.Bold)
            }
            RedOutline("Share position with any app", onShare)
            RedOutline("Call 112", onCall)
            Body("Garud cannot send texts by itself: you or a passer-by press send. It does not alert rescue services.",
                Color(0xFF4B5160), 14.sp)
        }
        Body("Beeping every 10 seconds so you can be found, until I'm OK.", faint, 15.sp, FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Heading(test: Boolean) {
    val faint = Color.White.copy(alpha = 0.82f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (test) "TEST: SIMULATED CRASH" else "CRASH DETECTED", color = Color.White, fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
        Kicker(Live.BETA_TEXT, faint)
    }
}

/** One huge white button; a single tap, so a hurt pilot can stop the alarm easily. */
@Composable
private fun OkButton(onOk: () -> Unit, heightDp: Int) {
    Box(
        Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(34.dp)).background(Color.White)
            .clickable(role = Role.Button, onClick = onOk).semantics { contentDescription = "I'm OK" },
        contentAlignment = Alignment.Center
    ) { Text("I'm OK", color = SosRed, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight) }
}

@Composable
private fun RedOutline(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).border(2.dp, SosRed, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = SosRed, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight) }
}

// ---------- settings section (Wave 3, S3) ----------

/** "Crash detection (beta)" in settings: switch, threshold, countdown, test the alarm, simulate a crash. */
@Composable
fun CrashSettingsSection(prefs: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    val c = LocalBento.current
    val context = LocalContext.current
    Spacer(Modifier.height(4.dp))
    Text("Crash detection (beta)", color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BETA", color = c.orange, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.orange.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp))
            Spacer(Modifier.width(8.dp))
            Body(Live.BETA_TEXT + ".", c.mu, 13.sp)
        }
        Toggle("Crash detection",
            if (prefs.crashOn) "Alarm and countdown after a hard impact and stillness" else "Off",
            prefs.crashOn) { v -> onChange { it.copy(crashOn = v) } }
        if (prefs.crashOn) {
            Options("Impact", listOf(3.0, 4.0, 5.0, 6.0), prefs.crashG, { "${it.toInt()} g" }) { g -> onChange { it.copy(crashG = g) } }
            Options("Countdown", listOf(30, 60, 90, 120), prefs.crashCountdownS, { "$it s" }) { s -> onChange { it.copy(crashCountdownS = s) } }
        }
        Body("After take-off, an impact over ${prefs.crashG.toInt()} g followed by 45 seconds of stillness starts a loud alarm " +
            "and a ${prefs.crashCountdownS} second countdown. If you do not tap I'm OK, the alert goes to your live link (when the " +
            "live service is set up), the SOS text to your contact opens ready to send, and the phone beeps every 10 seconds.",
            c.tx, 14.sp)
        Body("It does not call rescue services or send texts by itself. It can miss a crash and can go off by mistake. " +
            "While recording it reads the accelerometer about 15 times a second: a little more battery.", c.mu, 12.sp)
        Pill("Test the alarm", { CrashAlarm.test(context) }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Pill("Simulate a crash", {
            val ok = CrashWatch.simulate(context)
            val text = when {
                ok -> "Simulated flight started. The crash comes in about 30 seconds."
                !prefs.crashOn -> "Turn crash detection on first."
                else -> "Not while a flight is recording."
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }, Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
        Body("Simulate a crash starts a simulated flight that crashes about half a minute in, so you can see the whole " +
            "chain. The alert is sent as TEST and the SOS text starts with TEST ONLY. Real flights are never simulated.",
            c.mu, 12.sp)
        if (!Live.configured) Body("${Live.NOT_SET_UP_TEXT}: the alarm and the SOS text work, no alert goes online.", c.mu, 12.sp)
    }
}

@Composable
private fun <T> Options(label: String, options: List<T>, selected: T, text: (T) -> String, onPick: (T) -> Unit) {
    val c = LocalBento.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Kicker(label)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg).padding(3.dp)) {
            options.forEach { o ->
                val on = o == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) c.tx else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onPick(o) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(text(o), color = if (on) c.bg else c.mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1) }
            }
        }
    }
}
